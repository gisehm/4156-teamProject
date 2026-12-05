package com.coms4156.mealplanningservice.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * USDA FoodData Central values for one ingredient, and the amount of it
 * assumed in one serving. All nutrient values are per 100 g.
 *
 * @param fdcId         the USDA FoodData Central food ID
 * @param portionG      the grams of the ingredient in one serving
 * @param kcal          kilocalories
 * @param proteinG      grams of protein
 * @param fatG          grams of total fat
 * @param carbsG        grams of carbohydrate
 * @param saturatedFatG grams of saturated fat
 * @param sugarsG       grams of total sugars
 * @param fiberG        grams of dietary fiber
 * @param sodiumMg      milligrams of sodium
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record IngredientNutrient(
    @JsonProperty("fdc_id") long fdcId,
    @JsonProperty("portion_g") BigDecimal portionG,
    @JsonProperty("kcal_per_100g") BigDecimal kcal,
    @JsonProperty("protein_g_per_100g") BigDecimal proteinG,
    @JsonProperty("fat_g_per_100g") BigDecimal fatG,
    @JsonProperty("carbs_g_per_100g") BigDecimal carbsG,
    @JsonProperty("saturated_fat_g_per_100g") BigDecimal saturatedFatG,
    @JsonProperty("sugars_g_per_100g") BigDecimal sugarsG,
    @JsonProperty("fiber_g_per_100g") BigDecimal fiberG,
    @JsonProperty("sodium_mg_per_100g") BigDecimal sodiumMg) {

  /** Grams that the per-100 g values refer to. */
  private static final BigDecimal HUNDRED_GRAMS = BigDecimal.valueOf(100);

  /** Grams of salt per milligram of sodium (salt is 2.5 times sodium). */
  private static final BigDecimal SALT_G_PER_SODIUM_MG =
      new BigDecimal("0.0025");

  /**
   * Creates the values, treating a nutrient USDA does not report as zero.
   */
  public IngredientNutrient {
    kcal = zeroIfNull(kcal);
    proteinG = zeroIfNull(proteinG);
    fatG = zeroIfNull(fatG);
    carbsG = zeroIfNull(carbsG);
    saturatedFatG = zeroIfNull(saturatedFatG);
    sugarsG = zeroIfNull(sugarsG);
    fiberG = zeroIfNull(fiberG);
    sodiumMg = zeroIfNull(sodiumMg);
  }

  /**
   * Returns the nutrition in one serving's portion of this ingredient.
   *
   * @return the nutrition of one portion
   */
  public Nutrients perPortion() {
    BigDecimal factor = portionG.divide(HUNDRED_GRAMS);
    return new Nutrients(
        kcal.multiply(factor),
        fatG.multiply(factor),
        saturatedFatG.multiply(factor),
        carbsG.multiply(factor),
        sugarsG.multiply(factor),
        fiberG.multiply(factor),
        proteinG.multiply(factor),
        sodiumMg.multiply(factor).multiply(SALT_G_PER_SODIUM_MG));
  }

  /**
   * Returns the value, or zero if it is missing.
   *
   * @param value the value, may be null
   * @return the value or zero
   */
  private static BigDecimal zeroIfNull(final BigDecimal value) {
    return value == null ? BigDecimal.ZERO : value;
  }
}
