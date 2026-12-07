package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.coms4156.mealplanningservice.model.FindRecipeRequest;
import com.coms4156.mealplanningservice.model.IngredientNutrient;
import com.coms4156.mealplanningservice.service.MealPlanningService;
import com.coms4156.mealplanningservice.service.NutritionService;
import com.coms4156.mealplanningservice.service.StorageService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Tests for the nutrition rules of MealPlanningService.findRecipe:
 * max_calories, the nutrient-based diets and the calorie tie-break.
 */
@ExtendWith(MockitoExtension.class)
class FindRecipeNutritionTests {

  /**
   * Three 10-minute lunches. With the table below, one serving is:
   * L-chicken 120 kcal (75% protein), L-heavy 270 kcal (35% fat),
   * L-mid 180 kcal (89% carbohydrate).
   */
  private static final String CATALOG_JSON = "["
      + recipeJson("L-mid", "Rice") + ","
      + recipeJson("L-heavy", "Rice|Ghee") + ","
      + recipeJson("L-chicken", "Chicken") + "]";

  /** Per-100 g values and portions for the test ingredients. */
  private static final Map<String, IngredientNutrient> TABLE = Map.of(
      "rice", ingredient(50, "360", "7", "1", "80"),
      "ghee", ingredient(10, "900", "0", "100", "0"),
      "chicken", ingredient(100, "120", "22.5", "2.6", "0"));

  /** Mocked storage that serves the recipe catalog. */
  @Mock private StorageService storageService;

  /** The service under test. */
  private MealPlanningService service;

  private static String recipeJson(final String id,
      final String ingredients) {
    return "{\"id\":\"" + id + "\",\"name\":\"" + id + "\","
        + "\"course\":\"Lunch\",\"diet\":\"\",\"total_time\":10,"
        + "\"ingredients\":\"" + ingredients + "\"}";
  }

  private static IngredientNutrient ingredient(final int portion,
      final String kcal, final String protein, final String fat,
      final String carbs) {
    return new IngredientNutrient(1L, BigDecimal.valueOf(portion),
        new BigDecimal(kcal), new BigDecimal(protein), new BigDecimal(fat),
        new BigDecimal(carbs), null, null, null, null);
  }

  private static FindRecipeRequest lunch(final Integer maxCalories,
      final List<String> diets) {
    return new FindRecipeRequest("lunch", maxCalories, diets, null, null);
  }

  @BeforeEach
  void setUp() throws Exception {
    service = new MealPlanningService(storageService,
        new NutritionService(TABLE, ingredient -> Optional.empty()));
    when(storageService.readFile("food_recipes.json"))
        .thenReturn(CATALOG_JSON);
  }

  private String findId(final FindRecipeRequest request) throws Exception {
    return service.findRecipe(request).orElseThrow().getId();
  }

  @Test
  void withoutMaxCaloriesTiesGoToLowestRecipeId() throws Exception {
    assertEquals("L-chicken", findId(lunch(null, null)));
  }

  @Test
  void maxCaloriesExcludesHeavierRecipes() throws Exception {
    // L-heavy (270 kcal) is over the limit; L-mid (180) is closest to it.
    assertEquals("L-mid", findId(lunch(200, null)));
  }

  @Test
  void tiesGoToCaloriesClosestToMaxCalories() throws Exception {
    assertEquals("L-heavy", findId(lunch(300, null)));
    assertEquals("L-chicken", findId(lunch(150, null)));
  }

  @Test
  void noRecipeFitsAVeryLowCalorieLimit() throws Exception {
    assertTrue(service.findRecipe(lunch(100, null)).isEmpty());
  }

  @Test
  void maxCaloriesIncludesRecipesAtTheLimit() throws Exception {
    // L-mid is exactly 180 kcal, so it is allowed and closest to the limit.
    assertEquals("L-mid", findId(lunch(180, null)));
  }

  @Test
  void maxCaloriesOneBelowARecipeExcludesIt() throws Exception {
    assertEquals("L-chicken", findId(lunch(179, null)));
  }

  @Test
  void maxCaloriesOfOneIsValidButMatchesNothing() throws Exception {
    assertTrue(service.findRecipe(lunch(1, null)).isEmpty());
  }

  @Test
  void highProteinAndLowCarbUseEnergyShares() throws Exception {
    assertEquals("L-chicken", findId(lunch(300, List.of("high_protein"))));
    assertEquals("L-chicken", findId(lunch(300, List.of("low_carb"))));
  }

  @Test
  void lowFatExcludesRecipesWithTooMuchFatEnergy() throws Exception {
    // L-heavy gets 35% of its energy from fat, so L-mid is the closest
    // low-fat recipe to 300 kcal.
    assertEquals("L-mid", findId(lunch(300, List.of("low_fat"))));
  }

  @Test
  void nutritionForReturnsTheRecipeEstimate() throws Exception {
    assertEquals(new BigDecimal("270"), service.nutritionFor(
        service.findRecipe(lunch(300, null)).orElseThrow()).kcal());
  }
}
