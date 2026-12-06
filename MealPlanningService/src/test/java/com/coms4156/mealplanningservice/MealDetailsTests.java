package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.coms4156.mealplanningservice.mealplan.MealType;
import com.coms4156.mealplanningservice.mealplan.PlannedDay;
import com.coms4156.mealplanningservice.mealplan.PlanningRecipe;
import com.coms4156.mealplanningservice.mealplan.UpdateMealplanRequest;
import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.CreateMealPlanRequest;
import com.coms4156.mealplanningservice.model.MealPlan;
import com.coms4156.mealplanningservice.model.Nutrients;
import com.coms4156.mealplanningservice.service.CatalogMealPlanCandidates;
import com.coms4156.mealplanningservice.service.LocalFileStorageService;
import com.coms4156.mealplanningservice.service.MealPlanningService;
import com.coms4156.mealplanningservice.service.NutritionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Tests that each meal in a meal plan carries the recipe's name, URL,
 * ingredients and estimated nutrients.
 */
class MealDetailsTests {

  /** Example nutrition for one serving. */
  private static final Nutrients NUTRIENTS = new Nutrients(
      new BigDecimal("450"), new BigDecimal("12.5"), new BigDecimal("3.0"),
      new BigDecimal("60.0"), new BigDecimal("8.0"), new BigDecimal("5.5"),
      new BigDecimal("20.0"), new BigDecimal("1.2"));

  /** Folder holding the storage files for one test. */
  @TempDir
  private Path directory;

  /** Reads and writes JSON. */
  private final ObjectMapper mapper = new ObjectMapper();

  @Test
  void fromCatalogCopiesTheRecipeDetails() {
    PlanningRecipe meal = PlanningRecipe.fromCatalog(
        recipe("r1", "Lunch", "Rice | Spinach | ", 25), MealType.LUNCH,
        NUTRIENTS);

    assertEquals("r1", meal.sourceRecipeId());
    assertEquals(MealType.LUNCH, meal.mealType());
    assertEquals(new BigDecimal("450"), meal.calories());
    assertEquals(25, meal.totalTimeMinutes());
    assertEquals("Recipe r1", meal.name());
    assertEquals("https://example.com/r1", meal.url());
    assertEquals(List.of("Rice", "Spinach"), meal.ingredients());
    assertEquals(NUTRIENTS, meal.nutrients());
  }

  @Test
  void mealJsonHasAllDetails() {
    JsonNode json = mapper.valueToTree(PlanningRecipe.fromCatalog(
        recipe("r1", "Dinner", "Rice", 30), MealType.DINNER, NUTRIENTS));

    assertEquals("Recipe r1", json.path("name").asText());
    assertEquals("https://example.com/r1", json.path("url").asText());
    assertEquals("Rice", json.at("/ingredients/0").asText());
    assertEquals(450, json.at("/nutrients/kcal").asInt());
    assertEquals(12.5, json.at("/nutrients/fat_g").asDouble());
    assertEquals(20.0, json.at("/nutrients/protein_g").asDouble());
  }

  @Test
  void mealWithoutDetailsKeepsTheShortJson() {
    PlanningRecipe meal = new PlanningRecipe(
        "demo-1", MealType.BREAKFAST, new BigDecimal("500"), 10);
    JsonNode json = mapper.valueToTree(meal);

    assertNull(meal.name());
    assertNull(meal.ingredients());
    assertEquals(List.of("sourceRecipeId", "mealType", "calories",
        "totalTimeMinutes"), fieldNames(json));
  }

  @Test
  void ingredientListCannotBeChangedLater() {
    List<String> ingredients = new ArrayList<>(List.of("Rice"));
    PlanningRecipe meal = new PlanningRecipe("r1", MealType.LUNCH,
        BigDecimal.TEN, 5, "Rice bowl", null, ingredients, null);
    ingredients.add("Salt");

    assertEquals(List.of("Rice"), meal.ingredients());
    assertThrows(UnsupportedOperationException.class,
        () -> meal.ingredients().add("Salt"));
  }

  @Test
  void savedPlanKeepsDetailsWhenReadBack() throws Exception {
    MealPlan plan = plan(day(DayOfWeek.MONDAY,
        PlanningRecipe.fromCatalog(recipe("b", "Breakfast", "Oats", 5),
            MealType.BREAKFAST, NUTRIENTS)));

    MealPlan read = mapper.readValue(
        mapper.writeValueAsString(plan), MealPlan.class);

    PlanningRecipe breakfast = read.getSchedule().get(0).breakfast();
    assertEquals("Recipe b", breakfast.name());
    assertEquals(List.of("Oats"), breakfast.ingredients());
    assertEquals(NUTRIENTS, breakfast.nutrients());
    assertNull(read.getSchedule().get(0).lunch().name());
  }

  @Test
  void catalogCandidatesHaveRecipeDetails() throws Exception {
    MealPlanningService nutrition = mock(MealPlanningService.class);
    when(nutrition.nutritionFor(any(CatalogRecipe.class)))
        .thenReturn(NUTRIENTS);
    write("food_recipes.json", List.of(
        recipe("b", "Breakfast", "Oats | Banana", 10),
        recipe("d", "Dinner", "Rice", 20)));
    CatalogMealPlanCandidates candidates = new CatalogMealPlanCandidates(
        new LocalFileStorageService(directory.toString()), nutrition);

    List<PlanningRecipe> eligible = candidates.findEligible(
        CreateMealPlanRequest.parse(
            "{\"time_frame\":\"day\",\"max_calories\":2000,"
                + "\"max_prep_time_mins\":60}"));

    assertEquals(2, eligible.size());
    PlanningRecipe breakfast = eligible.get(0);
    assertEquals("Recipe b", breakfast.name());
    assertEquals("https://example.com/b", breakfast.url());
    assertEquals(List.of("Oats", "Banana"), breakfast.ingredients());
    assertEquals(NUTRIENTS, breakfast.nutrients());
    assertEquals(NUTRIENTS.kcal(), breakfast.calories());
  }

  @Test
  void patchSavesDetailsOfTheNewRecipe() throws Exception {
    CatalogRecipe replacement = recipe("new-lunch", "Lunch", "Rice | Egg", 15);
    write("food_recipes.json", List.of(replacement));
    write("mealplans.json", List.of(plan(day(DayOfWeek.MONDAY,
        meal("b", MealType.BREAKFAST)))));
    NutritionService nutrition = NutritionService.withSavedTableOnly();
    MealPlanningService service = new MealPlanningService(
        new LocalFileStorageService(directory.toString()), nutrition);
    UpdateMealplanRequest request = new UpdateMealplanRequest(
        DayOfWeek.MONDAY, MealType.LUNCH, "new-lunch");

    MealPlan updated = service.updateMealplan("client-1", "plan-1", request);

    PlanningRecipe lunch = updated.getSchedule().get(0).lunch();
    Nutrients expected = nutrition.nutritionFor(replacement);
    assertEquals("Recipe new-lunch", lunch.name());
    assertEquals("https://example.com/new-lunch", lunch.url());
    assertEquals(List.of("Rice", "Egg"), lunch.ingredients());
    assertEquals(expected, lunch.nutrients());
    assertEquals(expected.kcal(), lunch.calories());
    JsonNode stored = mapper.readTree(
        directory.resolve("mealplans.json").toFile());
    assertEquals("Recipe new-lunch",
        stored.at("/0/schedule/0/lunch/name").asText());
    assertFalse(stored.at("/0/schedule/0/breakfast").has("name"));
  }

  /**
   * Builds a catalog recipe with a predictable name and URL.
   *
   * @param id          the recipe ID
   * @param course      the meal course
   * @param ingredients the ingredient names separated by "|"
   * @param minutes     the total time in minutes
   * @return the recipe
   */
  private static CatalogRecipe recipe(final String id, final String course,
      final String ingredients, final int minutes) {
    CatalogRecipe recipe = new CatalogRecipe();
    recipe.setId(id);
    recipe.setName("Recipe " + id);
    recipe.setUrl("https://example.com/" + id);
    recipe.setCourse(course);
    recipe.setDiet("Vegetarian");
    recipe.setIngredients(ingredients);
    recipe.setTotalTimeMins(minutes);
    return recipe;
  }

  /**
   * Builds a meal without recipe details.
   *
   * @param id   the recipe ID
   * @param type the meal type
   * @return the meal
   */
  private static PlanningRecipe meal(final String id, final MealType type) {
    return new PlanningRecipe(id, type, new BigDecimal("100"), 5);
  }

  /**
   * Builds a day with the given breakfast and simple lunch and dinner.
   *
   * @param day       the day of the week
   * @param breakfast the breakfast
   * @return the day
   */
  private static PlannedDay day(final DayOfWeek day,
      final PlanningRecipe breakfast) {
    return new PlannedDay(day, breakfast, meal("l", MealType.LUNCH),
        meal("d", MealType.DINNER));
  }

  /**
   * Builds a one-day plan owned by client-1 with loose limits.
   *
   * @param day the planned day
   * @return the plan
   */
  private static MealPlan plan(final PlannedDay day) {
    return new MealPlan("plan-1", "client-1", "day", List.of(), List.of(),
        5000, 120, new ArrayList<>(List.of(day)));
  }

  /**
   * Writes a value as JSON into the test storage folder.
   *
   * @param file  the file name
   * @param value the value to write
   * @throws Exception if the file cannot be written
   */
  private void write(final String file, final Object value)
      throws Exception {
    Files.writeString(directory.resolve(file),
        mapper.writeValueAsString(value));
  }

  /**
   * Lists the field names of a JSON object in order.
   *
   * @param json the JSON object
   * @return the field names
   */
  private static List<String> fieldNames(final JsonNode json) {
    List<String> names = new ArrayList<>();
    json.fieldNames().forEachRemaining(names::add);
    return names;
  }
}
