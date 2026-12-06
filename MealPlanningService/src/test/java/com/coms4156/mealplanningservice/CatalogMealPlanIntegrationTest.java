package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.coms4156.mealplanningservice.mealplan.PlannedDay;
import com.coms4156.mealplanningservice.mealplan.PlanningRecipe;
import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.MealPlan;
import com.coms4156.mealplanningservice.service.LocalFileStorageService;
import com.coms4156.mealplanningservice.service.LocalMealPlanCandidates;
import com.coms4156.mealplanningservice.service.NutritionService;
import com.coms4156.mealplanningservice.service.StorageService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** AI-assisted integration tests with the real catalog and file storage. */
@SpringBootTest
@ActiveProfiles({"test", "local"})
@Import(CatalogMealPlanIntegrationTest.OfflineNutrition.class)
class CatalogMealPlanIntegrationTest {

  /** Fixed synthetic identities keep authentication independent of USDA. */
  private static final String CLIENTS = """
      [{"id":"owner","name":"Owner","apiKey":"owner-key"},
       {"id":"other","name":"Other","apiKey":"other-key"}]
      """;

  /** Real catalog constraints known to permit several days of alternatives. */
  private static final String WEEK = """
      {"time_frame":"week","max_calories":1800,"max_prep_time_mins":40}
      """;

  /** Shared storage and catalog are isolated from the repository's data. */
  @TempDir
  private static Path directory;

  /** Production file storage selected by the local profile. */
  @Autowired
  private StorageService storage;

  /** Real controller, service and provider graph without the demo profile. */
  @Autowired
  private WebApplicationContext context;

  /** The same saved USDA estimates used by the application's service. */
  @Autowired
  private NutritionService nutrition;

  /** Independent serializer for HTTP and file assertions. */
  private final ObjectMapper mapper = new ObjectMapper();

  /** Dispatches requests through the real Spring web context. */
  private MockMvc mvc;

  /** Complete original catalog indexed by stable source ID. */
  private Map<String, CatalogRecipe> catalog;

  /** Supplies offline nutrition while retaining the production estimator. */
  @TestConfiguration
  static class OfflineNutrition {

    /**
     * Uses the real saved table without any USDA API request.
     *
     * @return the production saved-table estimator
     */
    @Bean
    @Primary
    NutritionService savedNutrition() {
      return NutritionService.withSavedTableOnly();
    }
  }

  @DynamicPropertySource
  static void temporaryStorage(final DynamicPropertyRegistry registry) {
    registry.add("storage.local-directory", () -> directory.toString());
  }

  @BeforeEach
  void setUp() throws Exception {
    Files.writeString(directory.resolve("clients.json"), CLIENTS);
    Files.writeString(directory.resolve("mealplans.json"), "[]");
    try (InputStream input = getClass()
        .getResourceAsStream("/data/food_recipes.json")) {
      Files.writeString(directory.resolve("food_recipes.json"),
          new String(input.readAllBytes(), StandardCharsets.UTF_8));
    }
    List<CatalogRecipe> recipes = mapper.readValue(
        Files.readString(directory.resolve("food_recipes.json")),
        new TypeReference<>() { });
    catalog = recipes.stream().collect(Collectors.toMap(
        CatalogRecipe::getId, recipe -> recipe));
    Files.writeString(directory.resolve("libraries.json"), "[]");
    mvc = MockMvcBuilders.webAppContextSetup(context).build();
  }

  @Test
  void realCatalogWeekRoundTripsWithNutritionAndCachedSourceIds()
      throws Exception {
    assertInstanceOf(LocalFileStorageService.class, storage);
    assertTrue(context.getBeansOfType(LocalMealPlanCandidates.class).isEmpty());
    assertEquals(6278, catalog.size());
    MvcResult initial = postPlan("owner", "owner-key",
        WEEK.replace("week", "day"));
    assertEquals(201, initial.getResponse().getStatus());
    JsonNode existingPlan = json(initial);
    List<String> ids = new ArrayList<>(catalog.keySet());
    JsonNode foreign = mapper.readTree(mapper.writeValueAsString(Map.of(
        "clientId", "other", "catalogIds", List.of(ids.get(1)))));
    Files.writeString(directory.resolve("libraries.json"),
        mapper.writeValueAsString(List.of(foreign,
            Map.of("clientId", "owner", "catalogIds", List.of(ids.get(0))))));
    String catalogBefore = Files.readString(
        directory.resolve("food_recipes.json"));

    MvcResult response = postPlan("owner", "owner-key", WEEK);
    assertEquals(201, response.getResponse().getStatus());
    JsonNode json = json(response);
    MealPlan plan = mapper.treeToValue(json, MealPlan.class);
    assertEquals(plan.getId(), UUID.fromString(plan.getId()).toString());
    assertEquals("owner", plan.getClientId());
    assertEquals("week", plan.getTimeFrame());
    assertEquals(1800, plan.getMaxCalories());
    assertEquals(40, plan.getMaxPrepTimeMins());
    assertEquals(7, plan.getSchedule().size());
    Set<String> selected = assertSchedule(plan);

    MvcResult fetched = mvc.perform(get(
        "/v1/clients/owner/mealplan/" + plan.getId())
        .header("X-API-Key", "owner-key")).andReturn();
    assertEquals(200, fetched.getResponse().getStatus());
    assertEquals(json, json(fetched));
    assertEquals(2, stored("mealplans.json").size());
    assertEquals(existingPlan, stored("mealplans.json").get(0));
    assertEquals(json, stored("mealplans.json").get(1));
    JsonNode libraries = stored("libraries.json");
    assertEquals(foreign, libraries.get(0));
    JsonNode owner = libraries.get(1);
    Set<String> cached = new HashSet<>();
    owner.path("catalogIds").forEach(id -> cached.add(id.asText()));
    selected.add(ids.get(0));
    assertEquals(selected, cached);
    assertEquals(cached.size(), owner.path("catalogIds").size());
    assertEquals(CLIENTS, Files.readString(directory.resolve("clients.json")));
    assertEquals(catalogBefore,
        Files.readString(directory.resolve("food_recipes.json")));
  }

  @Test
  void failureAfterMondayDoesNotAppendPlanOrCacheRecipes() throws Exception {
    MvcResult first = postPlan("owner", "owner-key",
        WEEK.replace("week", "day"));
    assertEquals(201, first.getResponse().getStatus());
    MealPlan plan = mapper.treeToValue(json(first), MealPlan.class);
    List<CatalogRecipe> onlyOnePerSlot = plan.getSchedule().get(0).meals()
        .stream().map(meal -> catalog.get(meal.sourceRecipeId())).toList();
    Files.writeString(directory.resolve("food_recipes.json"),
        mapper.writeValueAsString(onlyOnePerSlot));
    Files.writeString(directory.resolve("libraries.json"), "[]");
    Map<String, String> before = snapshot();

    MvcResult failure = postPlan("owner", "owner-key", WEEK);

    assertEquals(422, failure.getResponse().getStatus());
    assertEquals("tuesday", json(failure).path("failed_day").asText());
    assertEquals(before, snapshot());
  }

  @Test
  void impossibleLargeDailyCapReturns422WithoutWriting() throws Exception {
    Map<String, String> before = snapshot();

    MvcResult failure = postPlan("owner", "owner-key",
        WEEK.replace("1800", "2147483647"));

    assertEquals(422, failure.getResponse().getStatus());
    assertEquals("monday", json(failure).path("failed_day").asText());
    assertEquals(before, snapshot());
  }

  @Test
  void normalProfilePreservesAuthAndValidationBeforeAnyWrites()
      throws Exception {
    Map<String, String> before = snapshot();

    assertEquals(401, postPlan("owner", null, "{")
        .getResponse().getStatus());
    assertEquals(403, postPlan("other", "owner-key", "{")
        .getResponse().getStatus());
    assertEquals(400, postPlan("owner", "owner-key", "{")
        .getResponse().getStatus());
    assertEquals(before, snapshot());
  }

  @Test
  void corruptPlanStorageReturns500BeforeLibraryIsChanged()
      throws Exception {
    Files.writeString(directory.resolve("mealplans.json"), "[");
    Map<String, String> before = snapshot();

    MvcResult failure = postPlan("owner", "owner-key", WEEK);

    assertEquals(500, failure.getResponse().getStatus());
    assertTrue(json(failure).hasNonNull("error"));
    assertEquals(before, snapshot());
  }

  private Set<String> assertSchedule(final MealPlan plan) {
    List<Set<String>> previousDays = new ArrayList<>();
    Set<String> selected = new HashSet<>();
    for (int index = 0; index < plan.getSchedule().size(); index++) {
      PlannedDay day = plan.getSchedule().get(index);
      assertEquals(DayOfWeek.MONDAY.plus(index), day.day());
      assertTrue(day.totalCalories().compareTo(BigDecimal.valueOf(1440)) >= 0);
      assertTrue(day.totalCalories().compareTo(BigDecimal.valueOf(1800)) <= 0);
      Set<String> used = new HashSet<>();
      for (PlanningRecipe meal : day.meals()) {
        CatalogRecipe recipe = catalog.get(meal.sourceRecipeId());
        assertFalse(meal.sourceRecipeId().startsWith("demo-"));
        assertEquals(recipe.getCourse().toUpperCase(java.util.Locale.ROOT),
            meal.mealType().name());
        assertEquals(recipe.getTotalTimeMins(), meal.totalTimeMinutes());
        assertTrue(meal.totalTimeMinutes() > 0);
        assertTrue(meal.totalTimeMinutes() <= 40);
        assertEquals(0, nutrition.nutritionFor(recipe).kcal()
            .compareTo(meal.calories()));
        used.add(meal.sourceRecipeId());
      }
      assertEquals(3, used.size());
      for (int previous = Math.max(0, index - 2);
          previous < index; previous++) {
        assertTrue(Collections.disjoint(used, previousDays.get(previous)));
      }
      previousDays.add(used);
      selected.addAll(used);
    }
    return selected;
  }

  private MvcResult postPlan(final String client, final String key,
      final String body) throws Exception {
    MockHttpServletRequestBuilder request = post(
        "/v1/clients/" + client + "/mealplan")
        .contentType(MediaType.APPLICATION_JSON).content(body);
    if (key != null) {
      request.header("X-API-Key", key);
    }
    return mvc.perform(request).andReturn();
  }

  private JsonNode json(final MvcResult result) throws IOException {
    return mapper.readTree(result.getResponse().getContentAsString());
  }

  private JsonNode stored(final String name) throws IOException {
    return mapper.readTree(Files.readString(directory.resolve(name)));
  }

  private Map<String, String> snapshot() throws IOException {
    Map<String, String> result = new HashMap<>();
    for (String name : List.of("clients.json", "food_recipes.json",
        "libraries.json", "mealplans.json")) {
      result.put(name, Files.readString(directory.resolve(name)));
    }
    return result;
  }
}
