package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.coms4156.mealplanningservice.controller.ApiController;
import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.Client;
import com.coms4156.mealplanningservice.model.FindRecipeRequest;
import com.coms4156.mealplanningservice.model.Nutrients;
import com.coms4156.mealplanningservice.service.MealPlanningService;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Controller tests for POST /v1/clients/{client_id}/recipes, with
 * MealPlanningService mocked.
 */
@ExtendWith(MockitoExtension.class)
class FindRecipeControllerTests {

  /** A valid find-recipe request body. */
  private static final String BODY = "{\"meal_type\":\"lunch\","
      + "\"max_calories\":400,\"diet_type\":[\"vegetarian\"],"
      + "\"allergens\":[\"peanuts\"],\"max_prep_time_mins\":40}";

  /** Mocked service that the controller calls. */
  @Mock private MealPlanningService mealPlanningService;

  /** MockMvc client used to send requests to the controller. */
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders
        .standaloneSetup(new ApiController(mealPlanningService))
        .build();
  }

  private void authenticateAs(final String clientId) throws Exception {
    when(mealPlanningService.authenticate("key-1"))
        .thenReturn(Optional.of(new Client(clientId, "Mary", "key-1")));
  }

  private static CatalogRecipe sampleRecipe() {
    CatalogRecipe recipe = new CatalogRecipe();
    recipe.setId("R-1");
    recipe.setName("Paneer rice");
    recipe.setUrl("https://example.com/r-1");
    recipe.setDescription("desc");
    recipe.setCourse("Lunch");
    recipe.setTotalTimeMins(20);
    recipe.setIngredients("Rice|Paneer");
    return recipe;
  }

  @Test
  void findRecipeReturns200WithSnakeCaseFields() throws Exception {
    authenticateAs("client-1");
    when(mealPlanningService.findRecipe(eq("client-1"), any()))
        .thenReturn(Optional.of(sampleRecipe()));

    mockMvc.perform(post("/v1/clients/client-1/recipes")
            .header("X-API-Key", "key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content(BODY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.recipe_id").value("R-1"))
        .andExpect(jsonPath("$.meal_type").value("lunch"))
        .andExpect(jsonPath("$.ingredients[1]").value("Paneer"))
        .andExpect(jsonPath("$.total_time_mins").value(20));

    ArgumentCaptor<FindRecipeRequest> request =
        ArgumentCaptor.forClass(FindRecipeRequest.class);
    verify(mealPlanningService)
        .findRecipe(eq("client-1"), request.capture());
    assertEquals(40, request.getValue().getMaxPrepTimeMins());
  }

  @Test
  void findRecipeReturnsEstimatedNutrients() throws Exception {
    authenticateAs("client-1");
    CatalogRecipe recipe = sampleRecipe();
    when(mealPlanningService.findRecipe(eq("client-1"), any()))
        .thenReturn(Optional.of(recipe));
    when(mealPlanningService.nutritionFor(recipe)).thenReturn(new Nutrients(
        new BigDecimal("350"), new BigDecimal("12.0"), new BigDecimal("4.1"),
        new BigDecimal("40.2"), new BigDecimal("6.3"), new BigDecimal("5.0"),
        new BigDecimal("18.5"), new BigDecimal("1.2")));

    mockMvc.perform(post("/v1/clients/client-1/recipes")
            .header("X-API-Key", "key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content(BODY))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.nutrients.kcal").value(350))
        .andExpect(jsonPath("$.nutrients.fat_g").value(12.0))
        .andExpect(jsonPath("$.nutrients.saturated_fat_g").value(4.1))
        .andExpect(jsonPath("$.nutrients.carbs_g").value(40.2))
        .andExpect(jsonPath("$.nutrients.sugars_g").value(6.3))
        .andExpect(jsonPath("$.nutrients.fiber_g").value(5.0))
        .andExpect(jsonPath("$.nutrients.protein_g").value(18.5))
        .andExpect(jsonPath("$.nutrients.salt_g").value(1.2));
  }

  @Test
  void findRecipeReturns401WithoutValidKey() throws Exception {
    when(mealPlanningService.authenticate(null)).thenReturn(Optional.empty());

    mockMvc.perform(post("/v1/clients/client-1/recipes")
            .contentType(MediaType.APPLICATION_JSON)
            .content(BODY))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void findRecipeReturns403ForAnotherClient() throws Exception {
    authenticateAs("client-2");

    mockMvc.perform(post("/v1/clients/client-1/recipes")
            .header("X-API-Key", "key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content(BODY))
        .andExpect(status().isForbidden());
  }

  @Test
  void findRecipeReturns404WhenNothingMatches() throws Exception {
    authenticateAs("client-1");
    when(mealPlanningService.findRecipe(eq("client-1"), any()))
        .thenReturn(Optional.empty());

    mockMvc.perform(post("/v1/clients/client-1/recipes")
            .header("X-API-Key", "key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content(BODY))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void findRecipeReturns401ForUnknownKey() throws Exception {
    when(mealPlanningService.authenticate("unknown"))
        .thenReturn(Optional.empty());

    mockMvc.perform(post("/v1/clients/client-1/recipes")
            .header("X-API-Key", "unknown")
            .contentType(MediaType.APPLICATION_JSON)
            .content(BODY))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error")
            .value("a valid X-API-Key header is required"));
  }

  @Test
  void findRecipeReturns400WhenJsonMalformed() throws Exception {
    // Spring rejects the body before the controller checks the API key.
    mockMvc.perform(post("/v1/clients/client-1/recipes")
            .header("X-API-Key", "key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"meal_type\":"))
        .andExpect(status().isBadRequest());

    verify(mealPlanningService, never()).findRecipe(any(), any());
  }

  @Test
  void findRecipeReturns400ForInvalidRequest() throws Exception {
    authenticateAs("client-1");
    when(mealPlanningService.findRecipe(eq("client-1"), any()))
        .thenThrow(new IllegalArgumentException("meal_type is required"));

    mockMvc.perform(post("/v1/clients/client-1/recipes")
            .header("X-API-Key", "key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("meal_type is required"));
  }
}
