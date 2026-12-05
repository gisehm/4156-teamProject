package com.coms4156.mealplanningservice.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * USDA FoodData Central values for one ingredient, and the amount of it
 * assumed in one serving.
 *
 * @param fdcId      the USDA FoodData Central food ID
 * @param portionG   the grams of the ingredient in one serving
 * @param kcal       kilocalories per 100 g
 * @param proteinG   grams of protein per 100 g
 * @param fatG       grams of fat per 100 g
 * @param carbsG     grams of carbohydrate per 100 g
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record IngredientNutrient(
    @JsonProperty("fdc_id") long fdcId,
    @JsonProperty("portion_g") BigDecimal portionG,
    @JsonProperty("kcal_per_100g") BigDecimal kcal,
    @JsonProperty("protein_g_per_100g") BigDecimal proteinG,
    @JsonProperty("fat_g_per_100g") BigDecimal fatG,
    @JsonProperty("carbs_g_per_100g") BigDecimal carbsG) {

  /** Grams that the per-100 g values refer to. */
  private static final BigDecimal HUNDRED_GRAMS = BigDecimal.valueOf(100);

  /**
   * Returns the nutrition in one serving's portion of this ingredient.
   *
   * @return the nutrition of one portion
   */
  public Nutrients perPortion() {
    BigDecimal factor = portionG.divide(HUNDRED_GRAMS);
    return new Nutrients(
        kcal.multiply(factor),
        proteinG.multiply(factor),
        fatG.multiply(factor),
        carbsG.multiply(factor));
  }
}
