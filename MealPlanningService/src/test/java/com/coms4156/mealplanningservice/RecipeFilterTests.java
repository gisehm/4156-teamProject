package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.Nutrients;
import com.coms4156.mealplanningservice.service.AllergenChecker;
import com.coms4156.mealplanningservice.service.DietChecker;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for AllergenChecker and DietChecker. */
class RecipeFilterTests {

  private static CatalogRecipe recipe(
      final String diet, final String ingredients) {
    CatalogRecipe recipe = new CatalogRecipe();
    recipe.setDiet(diet);
    recipe.setIngredients(ingredients);
    return recipe;
  }

  /**
   * Builds nutrition of 400 kcal with the given macronutrients.
   *
   * @param protein grams of protein
   * @param fat     grams of fat
   * @param carbs   grams of carbohydrate
   * @return the nutrition
   */
  private static Nutrients kcal400(final int protein, final int fat,
      final int carbs) {
    return new Nutrients(BigDecimal.valueOf(400), BigDecimal.valueOf(fat),
        BigDecimal.ZERO, BigDecimal.valueOf(carbs), BigDecimal.ZERO,
        BigDecimal.ZERO, BigDecimal.valueOf(protein), BigDecimal.ZERO);
  }

  @Test
  void highProteinNeedsAQuarterOfEnergyFromProtein() {
    CatalogRecipe dal = recipe("Vegetarian", "Dal");

    // 25 g protein = 100 kcal = 25% of 400 kcal.
    assertTrue(DietChecker.satisfies(dal, kcal400(25, 0, 0), "high_protein"));
    assertFalse(DietChecker.satisfies(dal, kcal400(24, 0, 0),
        "high_protein"));
  }

  @Test
  void lowFatAllowsAtMostThirtyPercentOfEnergyFromFat() {
    CatalogRecipe dal = recipe("Vegetarian", "Dal");

    // 13 g fat = 117 kcal = 29% of 400 kcal; 14 g = 126 kcal = 31.5%.
    assertTrue(DietChecker.satisfies(dal, kcal400(0, 13, 0), "low_fat"));
    assertFalse(DietChecker.satisfies(dal, kcal400(0, 14, 0), "low_fat"));
  }

  @Test
  void lowCarbAllowsAtMostAQuarterOfEnergyFromCarbs() {
    CatalogRecipe dal = recipe("Vegetarian", "Dal");

    assertTrue(DietChecker.satisfies(dal, kcal400(0, 0, 25), "low_carb"));
    assertFalse(DietChecker.satisfies(dal, kcal400(0, 0, 26), "low_carb"));
  }

  @Test
  void nutrientDietsFailWithoutEnergy() {
    CatalogRecipe water = recipe("Vegetarian", "Water");

    assertFalse(DietChecker.satisfies(water, Nutrients.ZERO, "low_fat"));
    assertFalse(DietChecker.satisfies(water, Nutrients.ZERO, "low_carb"));
    assertFalse(DietChecker.satisfies(water, Nutrients.ZERO,
        "high_protein"));
  }

  @Test
  void nutrientCheckStillAppliesIngredientDiets() {
    Nutrients lean = kcal400(40, 5, 10);

    assertFalse(DietChecker.satisfiesAll(recipe("Vegetarian", "Chicken"),
        lean, List.of("high_protein", "vegetarian")));
    assertTrue(DietChecker.satisfiesAll(recipe("Vegan", "Tofu"),
        lean, List.of("high_protein", "low_fat", "low_carb", "vegan")));
    assertThrows(IllegalArgumentException.class,
        () -> DietChecker.satisfies(recipe("Vegan", "Tofu"), lean, "keto"));
  }

  @Test
  void allergenMatchesWholeWordsIgnoringCase() {
    assertTrue(AllergenChecker.containsAllergen(
        List.of("Rice", "Roasted Peanuts"), "peanuts"));
    assertTrue(AllergenChecker.containsAllergen(
        List.of("All Purpose Flour"), "wheat"));
    assertFalse(AllergenChecker.containsAllergen(
        List.of("Eggplant", "Rice flour"), "eggs"));
  }

  @Test
  void multiWordAllergensMatchWithHyphens() {
    assertTrue(AllergenChecker.containsAllergen(
        List.of("All-purpose Flour"), "wheat"));
    assertTrue(AllergenChecker.containsAllergen(
        List.of("All - Purpose  flour"), "wheat"));
  }

  @Test
  void treeNutsIncludeDatasetVariants() {
    assertTrue(AllergenChecker.containsAllergen(
        List.of("Pine nuts"), "tree_nuts"));
    assertTrue(AllergenChecker.containsAllergen(
        List.of("Mixed nuts"), "tree_nuts"));
    assertTrue(AllergenChecker.containsAllergen(
        List.of("Nutella Spread"), "tree_nuts"));
    assertFalse(AllergenChecker.containsAllergen(
        List.of("Nutmeg powder", "Fresh coconut"), "tree_nuts"));
  }

  @Test
  void isFreeOfChecksEveryAllergen() {
    List<String> ingredients = List.of("Paneer", "Onion", "Salt");

    assertTrue(AllergenChecker.isFreeOf(ingredients, List.of("peanuts")));
    assertFalse(
        AllergenChecker.isFreeOf(ingredients, List.of("peanuts", "dairy")));
    assertTrue(AllergenChecker.isFreeOf(ingredients, List.of()));
  }

  @Test
  void unsupportedAllergenIsRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> AllergenChecker.containsAllergen(List.of("Rice"), "gluten"));
  }

  @Test
  void vegetarianRejectsMeatAndNonVegLabel() {
    assertTrue(DietChecker.satisfies(
        recipe("Vegetarian", "Rice|Onion"), "vegetarian"));
    assertFalse(DietChecker.satisfies(
        recipe("Vegetarian", "Rice|Chicken breast"), "vegetarian"));
    assertFalse(DietChecker.satisfies(
        recipe("Non Vegeterian", "Rice|Onion"), "vegetarian"));
  }

  @Test
  void veganAlsoRejectsDairyEggsAndHoney() {
    assertTrue(DietChecker.satisfies(
        recipe("Vegan", "Rice|Tofu|Onion"), "vegan"));
    assertFalse(DietChecker.satisfies(
        recipe("Vegetarian", "Rice|Ghee"), "vegan"));
    assertFalse(DietChecker.satisfies(
        recipe("Vegetarian", "Oats|Honey"), "vegan"));
  }

  @Test
  void vegetarianRejectsFishAndShellfish() {
    assertFalse(DietChecker.satisfies(
        recipe("Vegetarian", "Rice|Salmon fillet"), "vegetarian"));
    assertFalse(DietChecker.satisfies(
        recipe("Vegetarian", "Rice|Prawns"), "vegetarian"));
  }

  @Test
  void veganRejectsMeatMilkAndEggs() {
    assertFalse(DietChecker.satisfies(
        recipe("Non Vegeterian", "Rice|Onion"), "vegan"));
    assertFalse(DietChecker.satisfies(
        recipe("Vegetarian", "Oats|Milk"), "vegan"));
    assertFalse(DietChecker.satisfies(
        recipe("Vegetarian", "Rice|Boiled egg"), "vegan"));
  }

  @Test
  void missingDietLabelIsTreatedAsEmpty() {
    assertTrue(DietChecker.satisfies(recipe(null, "Rice|Dal"), "vegetarian"));
    assertFalse(DietChecker.satisfies(recipe(null, "Dal"), "high_protein"));
  }

  @Test
  void ingredientListHandlesEmptyValues() {
    assertTrue(recipe("Vegetarian", null).ingredientList().isEmpty());
    assertTrue(recipe("Vegetarian", "   ").ingredientList().isEmpty());
    assertEquals(List.of("Rice", "Dal"),
        recipe("Vegetarian", " Rice || Dal |").ingredientList());
  }

  @Test
  void highProteinUsesTheDatasetLabel() {
    assertTrue(DietChecker.satisfies(
        recipe("High Protein Vegetarian", "Dal"), "high_protein"));
    assertFalse(DietChecker.satisfies(
        recipe("Vegetarian", "Dal"), "high_protein"));
  }

  @Test
  void satisfiesAllRequiresEveryDiet() {
    CatalogRecipe dal = recipe("High Protein Vegetarian", "Dal|Ghee");

    assertTrue(DietChecker.satisfiesAll(
        dal, List.of("vegetarian", "high_protein", "low_fat")));
    assertFalse(DietChecker.satisfiesAll(
        dal, List.of("vegetarian", "vegan")));
  }

  @Test
  void unsupportedDietIsRejected() {
    assertThrows(IllegalArgumentException.class,
        () -> DietChecker.satisfies(recipe("Vegetarian", "Rice"), "keto"));
  }
}
