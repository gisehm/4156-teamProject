package com.coms4156.mealplanningservice.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Estimated nutrition for one serving of a recipe, in the order of the
 * project proposal's "nutrients" object.
 *
 * <p>The recipe catalog lists ingredient names without amounts, so these
 * values are estimates built from USDA FoodData Central values and a
 * standard portion of each ingredient.
 *
 * @param kcal          energy in kilocalories
 * @param fatG          total fat in grams
 * @param saturatedFatG saturated fat in grams
 * @param carbsG        carbohydrate in grams
 * @param sugarsG       total sugars in grams
 * @param fiberG        dietary fiber in grams
 * @param proteinG      protein in grams
 * @param saltG         salt in grams (sodium times 2.5)
 */
public record Nutrients(
    @JsonProperty("kcal") BigDecimal kcal,
    @JsonProperty("fat_g") BigDecimal fatG,
    @JsonProperty("saturated_fat_g") BigDecimal saturatedFatG,
    @JsonProperty("carbs_g") BigDecimal carbsG,
    @JsonProperty("sugars_g") BigDecimal sugarsG,
    @JsonProperty("fiber_g") BigDecimal fiberG,
    @JsonProperty("protein_g") BigDecimal proteinG,
    @JsonProperty("salt_g") BigDecimal saltG) {

  /** Nutrition with every value at zero. */
  public static final Nutrients ZERO = new Nutrients(
      BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
      BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

  /** Kilocalories in one gram of protein or carbohydrate. */
  private static final BigDecimal KCAL_PER_GRAM_PROTEIN_OR_CARBS =
      BigDecimal.valueOf(4);

  /** Kilocalories in one gram of fat. */
  private static final BigDecimal KCAL_PER_GRAM_FAT = BigDecimal.valueOf(9);

  /**
   * Returns the sum of this and another nutrition value.
   *
   * @param other the nutrition to add
   * @return the sum
   */
  public Nutrients plus(final Nutrients other) {
    return new Nutrients(
        kcal.add(other.kcal),
        fatG.add(other.fatG),
        saturatedFatG.add(other.saturatedFatG),
        carbsG.add(other.carbsG),
        sugarsG.add(other.sugarsG),
        fiberG.add(other.fiberG),
        proteinG.add(other.proteinG),
        saltG.add(other.saltG));
  }

  /**
   * Returns these values with kcal rounded to a whole number and grams
   * rounded to one decimal place.
   *
   * @return the rounded nutrition
   */
  public Nutrients rounded() {
    return new Nutrients(
        kcal.setScale(0, RoundingMode.HALF_UP),
        oneDecimal(fatG),
        oneDecimal(saturatedFatG),
        oneDecimal(carbsG),
        oneDecimal(sugarsG),
        oneDecimal(fiberG),
        oneDecimal(proteinG),
        oneDecimal(saltG));
  }

  /**
   * Returns the share of energy that comes from fat.
   *
   * @return a fraction between 0 and 1, or 0 if there is no energy
   */
  public double fatEnergyShare() {
    return energyShare(fatG, KCAL_PER_GRAM_FAT);
  }

  /**
   * Returns the share of energy that comes from protein.
   *
   * @return a fraction between 0 and 1, or 0 if there is no energy
   */
  public double proteinEnergyShare() {
    return energyShare(proteinG, KCAL_PER_GRAM_PROTEIN_OR_CARBS);
  }

  /**
   * Returns the share of energy that comes from carbohydrate.
   *
   * @return a fraction between 0 and 1, or 0 if there is no energy
   */
  public double carbsEnergyShare() {
    return energyShare(carbsG, KCAL_PER_GRAM_PROTEIN_OR_CARBS);
  }

  /**
   * Returns the share of energy that comes from one macronutrient.
   *
   * @param grams       the grams of the macronutrient
   * @param kcalPerGram the kilocalories in one gram of it
   * @return a fraction between 0 and 1, or 0 if there is no energy
   */
  private double energyShare(final BigDecimal grams,
      final BigDecimal kcalPerGram) {
    if (kcal.signum() <= 0) {
      return 0;
    }
    return grams.multiply(kcalPerGram).doubleValue() / kcal.doubleValue();
  }

  /**
   * Rounds a value to one decimal place.
   *
   * @param value the value
   * @return the rounded value
   */
  private static BigDecimal oneDecimal(final BigDecimal value) {
    return value.setScale(1, RoundingMode.HALF_UP);
  }
}
