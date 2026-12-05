package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.IngredientNutrient;
import com.coms4156.mealplanningservice.model.Nutrients;
import com.coms4156.mealplanningservice.service.NutritionService;
import com.coms4156.mealplanningservice.service.UsdaClient;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Unit tests for NutritionService and the nutrition models. */
@ExtendWith(MockitoExtension.class)
class NutritionServiceTests {

  /** Rice: 360 kcal per 100 g, 50 g per serving. */
  private static final IngredientNutrient RICE = ingredient(
      50, "360", "7", "1", "80");

  /** Oil: 900 kcal per 100 g, 10 g per serving. */
  private static final IngredientNutrient OIL = ingredient(
      10, "900", "0", "100", "0");

  /** Mocked USDA API client for ingredients missing from the table. */
  @Mock private UsdaClient usdaClient;

  /** The service under test, with a two-ingredient table. */
  private NutritionService service;

  private static IngredientNutrient ingredient(final int portion,
      final String kcal, final String protein, final String fat,
      final String carbs) {
    return new IngredientNutrient(1L, BigDecimal.valueOf(portion),
        new BigDecimal(kcal), new BigDecimal(protein), new BigDecimal(fat),
        new BigDecimal(carbs), null, null, null, null);
  }

  private static CatalogRecipe recipe(final String ingredients) {
    CatalogRecipe recipe = new CatalogRecipe();
    recipe.setIngredients(ingredients);
    return recipe;
  }

  /**
   * Builds rounded nutrition with the given kcal, protein, fat and carbs and
   * every other value at 0.0.
   *
   * @param kcal    kilocalories
   * @param protein grams of protein
   * @param fat     grams of fat
   * @param carbs   grams of carbohydrate
   * @return the nutrition
   */
  private static Nutrients nutrients(final String kcal, final String protein,
      final String fat, final String carbs) {
    BigDecimal zero = new BigDecimal("0.0");
    return new Nutrients(new BigDecimal(kcal), new BigDecimal(fat), zero,
        new BigDecimal(carbs), zero, zero, new BigDecimal(protein), zero);
  }

  @BeforeEach
  void setUp() {
    service = new NutritionService(
        Map.of("rice", RICE, "sunflower oil", OIL), usdaClient);
  }

  @Test
  void nutritionAddsOnePortionOfEachIngredient() {
    // 50 g rice: 180 kcal, 3.5 g protein, 0.5 g fat, 40 g carbs.
    // 10 g oil: 90 kcal, 10 g fat.
    Nutrients result =
        service.nutritionFor(recipe("Rice|Sunflower Oil"));

    assertEquals(nutrients("270", "3.5", "10.5", "40.0"), result);
  }

  @Test
  void nutritionMatchesNamesIgnoringCaseAndSpaces() {
    Nutrients result = service.nutritionFor(recipe("  RICE  "));

    assertEquals(new BigDecimal("180"), result.kcal());
  }

  @Test
  void nutritionOfRecipeWithoutIngredientsIsZero() {
    assertEquals(nutrients("0", "0.0", "0.0", "0.0"),
        service.nutritionFor(recipe(null)));
  }

  @Test
  void unknownIngredientIsLookedUpOnceThroughTheApi() {
    when(usdaClient.lookup("paneer"))
        .thenReturn(Optional.of(ingredient(100, "300", "20", "25", "3")));

    Nutrients first = service.nutritionFor(recipe("Rice|Paneer"));
    Nutrients second = service.nutritionFor(recipe("Paneer"));

    assertEquals(new BigDecimal("480"), first.kcal());
    assertEquals(new BigDecimal("300"), second.kcal());
    verify(usdaClient, times(1)).lookup("paneer");
  }

  @Test
  void ingredientUnknownToTheApiAddsNothing() {
    when(usdaClient.lookup("mystery spice")).thenReturn(Optional.empty());

    Nutrients result = service.nutritionFor(recipe("Rice|Mystery Spice"));

    assertEquals(new BigDecimal("180"), result.kcal());
  }

  @Test
  void savedIngredientsDoNotCallTheApi() {
    service.nutritionFor(recipe("Rice|Sunflower Oil"));

    verify(usdaClient, never()).lookup(anyString());
  }

  @Test
  void savedUsdaTableCoversCommonIngredients() {
    NutritionService saved = NutritionService.withSavedTableOnly();

    Nutrients salt = saved.nutritionFor(recipe("Salt|Water"));
    Nutrients meal = saved.nutritionFor(
        recipe("Rice|Onion|Sunflower Oil|Turmeric powder"));

    assertEquals(BigDecimal.ZERO, salt.kcal().stripTrailingZeros());
    assertTrue(meal.kcal().intValue() > 200);
    assertTrue(meal.kcal().intValue() < 400);
  }

  @Test
  void savedUsdaTableGivesTheReadmeExampleEstimate() {
    // Recipe 13EEA8BB8-2860, the README's POST /recipes example.
    Nutrients juice = NutritionService.withSavedTableOnly().nutritionFor(
        recipe("Bottle gourd (lauki)|Spinach Leaves (Palak)|Cucumber"
            + "|Ginger|Cumin seeds|Black Salt|Lemon|Water"));

    assertEquals(new Nutrients(new BigDecimal("48"), new BigDecimal("0.7"),
        new BigDecimal("0.1"), new BigDecimal("9.8"), new BigDecimal("1.8"),
        new BigDecimal("2.7"), new BigDecimal("3.4"), new BigDecimal("1.1")),
        juice);
  }

  @Test
  void portionScalesOtherNutrientsAndTurnsSodiumIntoSalt() {
    // 50 g of an ingredient with, per 100 g, 4 g saturated fat, 10 g
    // sugars, 6 g fiber and 400 mg sodium (1 g of salt).
    IngredientNutrient bread = new IngredientNutrient(2L,
        BigDecimal.valueOf(50), new BigDecimal("265"), new BigDecimal("9"),
        new BigDecimal("3.2"), new BigDecimal("49"), new BigDecimal("4"),
        new BigDecimal("10"), new BigDecimal("6"), new BigDecimal("400"));

    Nutrients portion = bread.perPortion().rounded();

    assertEquals(new BigDecimal("2.0"), portion.saturatedFatG());
    assertEquals(new BigDecimal("5.0"), portion.sugarsG());
    assertEquals(new BigDecimal("3.0"), portion.fiberG());
    assertEquals(new BigDecimal("0.5"), portion.saltG());
  }

  @Test
  void missingUsdaValuesCountAsZero() {
    IngredientNutrient sparse = new IngredientNutrient(3L,
        BigDecimal.TEN, null, null, null, null, null, null, null, null);

    assertEquals(nutrients("0", "0.0", "0.0", "0.0"),
        sparse.perPortion().rounded());
  }

  @Test
  void energySharesUseFourAndNineKcalPerGram() {
    Nutrients meal = nutrients("400", "25", "10", "50");

    assertEquals(0.25, meal.proteinEnergyShare(), 1e-9);
    assertEquals(0.225, meal.fatEnergyShare(), 1e-9);
    assertEquals(0.5, meal.carbsEnergyShare(), 1e-9);
  }

  @Test
  void energySharesAreZeroWithoutEnergy() {
    Nutrients empty = Nutrients.ZERO;

    assertEquals(0, empty.proteinEnergyShare());
    assertEquals(0, empty.fatEnergyShare());
    assertEquals(0, empty.carbsEnergyShare());
  }

  @Test
  void roundedKeepsWholeKcalAndOneDecimalGram() {
    Nutrients exact = nutrients("270.46", "3.45", "10.04", "39.96");

    assertEquals(nutrients("270", "3.5", "10.0", "40.0"), exact.rounded());
  }

  @Test
  void portionScalesPerHundredGramValues() {
    assertEquals(nutrients("180", "3.5", "0.5", "40.0"),
        RICE.perPortion().rounded());
  }
}
