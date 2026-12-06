package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.coms4156.mealplanningservice.mealplan.MealType;
import com.coms4156.mealplanningservice.mealplan.PlannedDay;
import com.coms4156.mealplanningservice.mealplan.PlanningRecipe;
import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.CreateMealPlanRequest;
import com.coms4156.mealplanningservice.model.Nutrients;
import com.coms4156.mealplanningservice.service.CatalogMealPlanCandidates;
import com.coms4156.mealplanningservice.service.LocalFileStorageService;
import com.coms4156.mealplanningservice.service.MealPlanningService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** AI-assisted tests of real candidate filtering and library persistence. */
class CatalogMealPlanCandidatesTest {

  /** Isolated files read and written by the production storage class. */
  @TempDir
  private Path directory;

  /** Encodes typed catalog fixtures and inspects saved libraries. */
  private final ObjectMapper mapper = new ObjectMapper();

  /** Shared nutrition entry point with deterministic test estimates. */
  private MealPlanningService shared;

  /** Candidate provider under test. */
  private CatalogMealPlanCandidates candidates;

  @BeforeEach
  void setUp() throws Exception {
    shared = mock(MealPlanningService.class);
    when(shared.nutritionFor(any(CatalogRecipe.class)))
        .thenReturn(nutrition(500, 75, 10, 25));
    candidates = new CatalogMealPlanCandidates(
        new LocalFileStorageService(directory.toString()), shared);
    Files.writeString(directory.resolve("libraries.json"), "[]");
  }

  @Test
  void filtersEverySlotByDietAllergensAndPositiveBoundedTime()
      throws Exception {
    writeCatalog(List.of(
        recipe("B", "bReAkFaSt", 40, "Rice"),
        recipe("L", "Lunch", 10, "Rice"),
        recipe("D", "DINNER", 20, "Rice"),
        recipe("dairy", "Breakfast", 1, "Milk"),
        recipe("meat", "Lunch", 1, "Chicken"),
        recipe("slow", "Dinner", 41, "Rice"),
        recipe("missing-time", "Dinner", 0, "Rice"),
        recipe("other-course", "Snack", 1, "Rice")));
    String before = Files.readString(directory.resolve("food_recipes.json"));

    List<PlanningRecipe> eligible = candidates.findEligible(
        request(List.of("vegan"), List.of("dairy")));

    assertEquals(Set.of("B", "L", "D"), ids(eligible));
    assertEquals(Set.of(MealType.BREAKFAST, MealType.LUNCH, MealType.DINNER),
        eligible.stream().map(PlanningRecipe::mealType)
            .collect(Collectors.toSet()));
    assertTrue(eligible.stream().allMatch(
        recipe -> recipe.calories().compareTo(BigDecimal.valueOf(500)) == 0));
    assertEquals(40, eligible.stream()
        .filter(recipe -> "B".equals(recipe.sourceRecipeId()))
        .findFirst().orElseThrow().totalTimeMinutes());
    assertEquals(before,
        Files.readString(directory.resolve("food_recipes.json")));
    assertEquals("[]", Files.readString(directory.resolve("libraries.json")));
  }

  @Test
  void appliesAllNutritionDietsAndSkipsUnknownEnergy() throws Exception {
    writeCatalog(List.of(
        recipe("good", "Breakfast", 10, "Rice"),
        recipe("fat", "Lunch", 10, "Rice"),
        recipe("protein", "Lunch", 10, "Rice"),
        recipe("carbs", "Dinner", 10, "Rice"),
        recipe("unknown", "Dinner", 10, "Rice")));
    when(shared.nutritionFor(any(CatalogRecipe.class))).thenAnswer(call -> {
      CatalogRecipe recipe = call.getArgument(0);
      return switch (recipe.getId()) {
        case "fat" -> nutrition(500, 75, 40, 25);
        case "protein" -> nutrition(500, 5, 10, 25);
        case "carbs" -> nutrition(500, 75, 10, 100);
        case "unknown" -> Nutrients.ZERO;
        default -> nutrition(500, 75, 10, 25);
      };
    });

    assertEquals(Set.of("good"), ids(candidates.findEligible(request(
        List.of("low_fat", "high_protein", "low_carb"), List.of()))));
    assertEquals(Set.of("good", "fat", "protein", "carbs"),
        ids(candidates.findEligible(request(List.of(), List.of()))));
  }

  @Test
  void emptyCatalogReturnsNoCandidatesAndMalformedJsonFails()
      throws Exception {
    writeCatalog(List.of());
    assertTrue(candidates.findEligible(request(List.of(), List.of()))
        .isEmpty());
    Files.writeString(directory.resolve("food_recipes.json"), "[");

    assertThrows(IOException.class,
        () -> candidates.findEligible(request(List.of(), List.of())));
    assertEquals("[]", Files.readString(directory.resolve("libraries.json")));
  }

  @Test
  void remembersDistinctSelectionsPreservingOwnersAndExistingIds()
      throws Exception {
    Files.writeString(directory.resolve("libraries.json"), """
        [{"clientId":"other","catalogIds":["foreign"]},
         {"clientId":"owner","catalogIds":["B","retained"]}]
        """);
    List<PlannedDay> schedule = List.of(day(DayOfWeek.MONDAY),
        day(DayOfWeek.THURSDAY));

    candidates.rememberSelected("owner", schedule);

    JsonNode saved = mapper.readTree(
        Files.readString(directory.resolve("libraries.json")));
    assertEquals(2, saved.size());
    assertEquals(mapper.readTree("""
        {"clientId":"other","catalogIds":["foreign"]}
        """), saved.get(0));
    assertEquals("owner", saved.get(1).path("clientId").asText());
    assertEquals(Set.of("B", "L", "D", "retained"),
        stringSet(saved.get(1).path("catalogIds")));
    assertEquals(4, saved.get(1).path("catalogIds").size());
    String before = Files.readString(directory.resolve("libraries.json"));
    candidates.rememberSelected("owner", schedule);
    assertEquals(before, Files.readString(directory.resolve("libraries.json")));
  }

  @Test
  void createsTheOwnersLibraryWithoutAddingAnotherClientsSelections()
      throws Exception {
    candidates.rememberSelected("owner", List.of(day(DayOfWeek.MONDAY)));

    JsonNode saved = mapper.readTree(
        Files.readString(directory.resolve("libraries.json")));
    assertEquals(1, saved.size());
    assertEquals("owner", saved.get(0).path("clientId").asText());
    assertEquals(Set.of("B", "L", "D"),
        stringSet(saved.get(0).path("catalogIds")));
  }

  @Test
  void malformedLibraryIsNotOverwritten() throws Exception {
    Files.writeString(directory.resolve("libraries.json"), "[");

    assertThrows(IOException.class, () -> candidates.rememberSelected(
        "owner", List.of(day(DayOfWeek.MONDAY))));
    assertEquals("[", Files.readString(directory.resolve("libraries.json")));
  }

  private void writeCatalog(final List<CatalogRecipe> recipes)
      throws IOException {
    Files.writeString(directory.resolve("food_recipes.json"),
        mapper.writeValueAsString(recipes));
  }

  private static CatalogRecipe recipe(final String id, final String course,
      final int time, final String ingredients) {
    CatalogRecipe recipe = new CatalogRecipe();
    recipe.setId(id);
    recipe.setName(id);
    recipe.setCourse(course);
    recipe.setTotalTimeMins(time);
    recipe.setDiet("Vegetarian");
    recipe.setIngredients(ingredients);
    return recipe;
  }

  private static CreateMealPlanRequest request(final List<String> diets,
      final List<String> allergens) {
    return new CreateMealPlanRequest("week", 1800, diets, allergens, 40);
  }

  private static Nutrients nutrition(final int kcal, final int protein,
      final int fat, final int carbs) {
    return new Nutrients(BigDecimal.valueOf(kcal), BigDecimal.valueOf(fat),
        BigDecimal.ZERO, BigDecimal.valueOf(carbs), BigDecimal.ZERO,
        BigDecimal.ZERO, BigDecimal.valueOf(protein), BigDecimal.ZERO);
  }

  private static Set<String> ids(final List<PlanningRecipe> recipes) {
    return recipes.stream().map(PlanningRecipe::sourceRecipeId)
        .collect(Collectors.toSet());
  }

  private static Set<String> stringSet(final JsonNode values) {
    Set<String> result = new HashSet<>();
    values.forEach(value -> result.add(value.asText()));
    return result;
  }

  private static PlannedDay day(final DayOfWeek day) {
    return new PlannedDay(day, planned("B", MealType.BREAKFAST),
        planned("L", MealType.LUNCH), planned("D", MealType.DINNER));
  }

  private static PlanningRecipe planned(final String id, final MealType type) {
    return new PlanningRecipe(id, type, BigDecimal.valueOf(500), 10);
  }
}
