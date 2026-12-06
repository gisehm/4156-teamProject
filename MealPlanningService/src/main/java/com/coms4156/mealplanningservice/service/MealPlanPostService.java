package com.coms4156.mealplanningservice.service;

import com.coms4156.mealplanningservice.mealplan.MealPlanGenerator;
import com.coms4156.mealplanningservice.mealplan.PlannedDay;
import com.coms4156.mealplanningservice.model.CreateMealPlanRequest;
import com.coms4156.mealplanningservice.model.MealPlan;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Generates complete plans before saving their library and shared model. */
@Service
public final class MealPlanPostService {

  /** The same storage filename used by the team's GET implementation. */
  private static final String PLANS_FILE = "mealplans.json";

  /** Shared storage abstraction; local and test storage use the same format. */
  private final StorageService storage;

  /** Profile-selected catalog or explicit synthetic demo candidates. */
  private final MealPlanCandidates candidates;

  /** The existing scheduling algorithm. */
  private final MealPlanGenerator generator = new MealPlanGenerator();

  /** Stored data must be one complete JSON value, not concatenated JSON. */
  private final ObjectMapper mapper = new ObjectMapper()
      .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

  /**
   * Connects eligible recipes to the team's storage abstraction.
   *
   * @param storage    shared storage
   * @param candidates the selected recipe source
   */
  public MealPlanPostService(
      final StorageService storage,
      final MealPlanCandidates candidates) {
    this.storage = storage;
    this.candidates = candidates;
  }

  /**
   * Generates a complete schedule, then caches IDs and saves the plan.
   *
   * Synchronization prevents lost appends within this service instance.
   * These JSON files are not a transaction or a multi-instance lock.
   * A failed plan write can leave valid recipe IDs in the client's cache.
   *
   * @param clientId authenticated owning client
   * @param request  validated constraints
   * @return the stored plan, with the UUID used by GET and DELETE
   * @throws IOException if existing data is invalid or cannot be written
   */
  public synchronized MealPlan create(
      final String clientId, final CreateMealPlanRequest request)
      throws IOException {
    if (clientId == null || clientId.isBlank()) {
      throw new IllegalArgumentException("an owning client is required");
    }
    int days = "week".equals(request.timeFrame()) ? 7 : 1;
    List<PlannedDay> schedule = generator.generate(
        candidates.findEligible(request), days,
        BigDecimal.valueOf(request.maxCalories()));
    MealPlan plan = new MealPlan(
        UUID.randomUUID().toString(), clientId, request.timeFrame(),
        request.dietTypes(), request.allergens(), request.maxCalories(),
        request.maxPrepTimeMins(), schedule);

    List<MealPlan> previous = mapper.readValue(
        storage.readFile(PLANS_FILE), new TypeReference<>() {
        });
    if (previous == null || previous.stream().anyMatch(p -> p == null)) {
      throw new IOException("mealplans.json must contain a plan array");
    }
    List<MealPlan> plans = new ArrayList<>(previous);
    plans.add(plan);
    candidates.rememberSelected(clientId, schedule);
    storage.writeFile(PLANS_FILE,
        mapper.writerWithDefaultPrettyPrinter().writeValueAsString(plans));
    return plan;
  }
}
