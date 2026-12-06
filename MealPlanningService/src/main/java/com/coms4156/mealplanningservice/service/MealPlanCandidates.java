package com.coms4156.mealplanningservice.service;

import com.coms4156.mealplanningservice.mealplan.PlannedDay;
import com.coms4156.mealplanningservice.mealplan.PlanningRecipe;
import com.coms4156.mealplanningservice.model.CreateMealPlanRequest;
import java.io.IOException;
import java.util.List;

/** Provides eligible recipes and remembers selected catalog references. */
public interface MealPlanCandidates {

  /**
   * Loads all recipes that satisfy the request's per-recipe restrictions.
   *
   * @param request validated plan constraints
   * @return candidates retaining stable source IDs and estimated calories
   * @throws IOException if candidate data cannot be read
   */
  List<PlanningRecipe> findEligible(CreateMealPlanRequest request)
      throws IOException;

  /**
   * Remembers a complete plan's selected IDs when backed by a real catalog.
   *
   * @param clientId the owning client
   * @param schedule the complete generated schedule
   * @throws IOException if the recipe library cannot be updated
   */
  default void rememberSelected(
      final String clientId, final List<PlannedDay> schedule)
      throws IOException {
    // Synthetic demo candidates do not belong in a real recipe library.
  }
}
