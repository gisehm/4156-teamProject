package com.coms4156.mealplanningservice.service;

import com.coms4156.mealplanningservice.mealplan.MealType;
import com.coms4156.mealplanningservice.mealplan.PlannedDay;
import com.coms4156.mealplanningservice.mealplan.PlanningRecipe;
import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.ClientLibrary;
import com.coms4156.mealplanningservice.model.CreateMealPlanRequest;
import com.coms4156.mealplanningservice.model.Nutrients;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/** Uses the real catalog and shared standard-portion nutrition estimates. */
@Service
@Profile("!mealplan-demo")
public final class CatalogMealPlanCandidates implements MealPlanCandidates {

  /** Shared local-file or Google Cloud Storage implementation. */
  private final StorageService storage;

  /** Uses the same nutrition calculation as the recipe endpoint. */
  private final MealPlanningService recipes;

  /** Rejects concatenated or malformed storage documents. */
  private final ObjectMapper mapper = new ObjectMapper()
      .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

  /**
   * Connects catalog storage and the shared nutrition service.
   *
   * @param storage shared storage
   * @param recipes shared recipe and nutrition operations
   */
  public CatalogMealPlanCandidates(
      final StorageService storage, final MealPlanningService recipes) {
    this.storage = storage;
    this.recipes = recipes;
  }

  /** {@inheritDoc} */
  @Override
  public List<PlanningRecipe> findEligible(
      final CreateMealPlanRequest request) throws IOException {
    List<CatalogRecipe> catalog = mapper.readValue(
        storage.readFile("food_recipes.json"), new TypeReference<>() { });
    if (catalog == null || catalog.contains(null)) {
      throw new IOException("the recipe catalog must contain a recipe array");
    }
    List<PlanningRecipe> eligible = new ArrayList<>();
    for (CatalogRecipe recipe : catalog) {
      MealType type = mealType(recipe.getCourse());
      if (type == null || recipe.getId() == null || recipe.getId().isBlank()
          || recipe.getTotalTimeMins() <= 0
          || recipe.getTotalTimeMins() > request.maxPrepTimeMins()
          || !AllergenChecker.isFreeOf(
              recipe.ingredientList(), request.allergens())) {
        continue;
      }
      Nutrients nutrients = recipes.nutritionFor(recipe);
      if (nutrients.kcal().signum() > 0
          && nutrients.kcal().compareTo(
              BigDecimal.valueOf(request.maxCalories())) <= 0
          && DietChecker.satisfiesAll(
              recipe, nutrients, request.dietTypes())) {
        eligible.add(new PlanningRecipe(recipe.getId(), type,
            nutrients.kcal(), recipe.getTotalTimeMins()));
      }
    }
    return List.copyOf(eligible);
  }

  /** {@inheritDoc} */
  @Override
  public void rememberSelected(
      final String clientId, final List<PlannedDay> schedule)
      throws IOException {
    List<ClientLibrary> stored = mapper.readValue(
        storage.readFile("libraries.json"), new TypeReference<>() { });
    if (stored == null || stored.stream().anyMatch(library ->
        library == null || library.getClientId() == null
            || library.getCatalogIds() == null)) {
      throw new IOException("libraries.json must contain client libraries");
    }
    List<ClientLibrary> libraries = new ArrayList<>(stored);
    ClientLibrary library = libraries.stream()
        .filter(item -> clientId.equals(item.getClientId()))
        .findFirst().orElse(null);
    Set<String> ids = new LinkedHashSet<>();
    if (library != null) {
      ids.addAll(library.getCatalogIds());
    }
    for (PlannedDay day : schedule) {
      for (PlanningRecipe recipe : day.meals()) {
        ids.add(recipe.sourceRecipeId());
      }
    }
    List<String> selected = new ArrayList<>(ids);
    if (library == null) {
      libraries.add(new ClientLibrary(clientId, selected));
    } else {
      if (selected.equals(library.getCatalogIds())) {
        return;
      }
      library.setCatalogIds(selected);
    }
    storage.writeFile("libraries.json",
        mapper.writerWithDefaultPrettyPrinter()
            .writeValueAsString(libraries));
  }

  /**
   * Matches only the three meal slots supported by the shared scheduler.
   *
   * @param course the catalog course label
   * @return the supported meal type, or null for another or missing course
   */
  private static MealType mealType(final String course) {
    if (course == null) {
      return null;
    }
    try {
      return MealType.valueOf(course.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return null;
    }
  }
}
