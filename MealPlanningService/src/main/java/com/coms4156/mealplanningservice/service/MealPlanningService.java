package com.coms4156.mealplanningservice.service;

import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.Client;
import com.coms4156.mealplanningservice.model.ClientLibrary;
import com.coms4156.mealplanningservice.model.FindRecipeRequest;
import com.coms4156.mealplanningservice.model.MealPlan;
import com.coms4156.mealplanningservice.model.Nutrients;
import com.coms4156.mealplanningservice.mealplan.MealType;
import com.coms4156.mealplanningservice.mealplan.PlannedDay;
import com.coms4156.mealplanningservice.mealplan.PlanningRecipe;
import com.coms4156.mealplanningservice.mealplan.UpdateMealplanRequest;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/** Service for Meal Planning business logic. */
@Service
public class MealPlanningService {

  /** Name of the file that stores the registered clients. */
  private static final String CLIENTS_FILE = "clients.json";

  /** Name of the file that stores the saved meal plans. */
  private static final String MEAL_PLANS_FILE = "mealplans.json";

  /** Name of the file that stores the recipe catalog. */
  private static final String CATALOG_FILE = "food_recipes.json";

  /** Name of the file that stores client's recipe library. */
  private static final String LIBRARY_FILE = "libraries.json";

  /** The object mapper. */
  private final ObjectMapper objectMapper = new ObjectMapper();

  /** The storage service. */
  private final StorageService storageService;

  /** Estimates the nutrition of catalog recipes. */
  private final NutritionService nutritionService;

  /**
   * Constructs the service with nutrition from the saved USDA table only.
   *
   * @param storageService the storage service
   */
  public MealPlanningService(final StorageService storageService) {
    this(storageService, NutritionService.withSavedTableOnly());
  }

  /**
   * Constructs the service.
   *
   * @param storageService   the storage service
   * @param nutritionService estimates the nutrition of catalog recipes
   */
  @Autowired
  public MealPlanningService(final StorageService storageService,
      final NutritionService nutritionService) {
    this.storageService = storageService;
    this.nutritionService = nutritionService;
  }

  /**
   * Estimates the nutrition of one serving of a catalog recipe.
   *
   * @param recipe the catalog recipe
   * @return the estimated kcal, protein, fat and carbohydrate
   */
  public Nutrients nutritionFor(final CatalogRecipe recipe) {
    return nutritionService.nutritionFor(recipe);
  }

  /**
   * Reads a list from a JSON file.
   *
   * @param <T>      the element type
   * @param fileName the file name
   * @param typeRef  the type reference
   * @return the list
   * @throws IOException if an I/O error occurs
   */
  private <T> List<T> readList(
      final String fileName,
      final TypeReference<List<T>> typeRef) throws IOException {
    String json = storageService.readFile(fileName);
    return objectMapper.readValue(json, typeRef);
  }

  /**
   * Writes a list to a JSON file.
   *
   * @param <T>      the element type
   * @param fileName the file name
   * @param list     the list to write
   * @throws IOException if an I/O error occurs
   */
  private <T> void writeList(final String fileName, final List<T> list)
      throws IOException {
    String json = objectMapper
        .writerWithDefaultPrettyPrinter().writeValueAsString(list);
    storageService.writeFile(fileName, json);
  }

  /**
   * Finds the client that owns the given API key.
   *
   * @param apiKey the key from the X-API-Key header, may be null
   * @return the matching client, or empty if the key is missing or unknown
   * @throws IOException if the clients file cannot be read
   */
  public Optional<Client> authenticate(final String apiKey)
      throws IOException {
    if (apiKey == null || apiKey.isBlank()) {
      return Optional.empty();
    }
    List<Client> clients = objectMapper.readValue(
        storageService.readFile(CLIENTS_FILE), new TypeReference<>() {
        });
    return clients.stream()
        .filter(client -> apiKey.equals(client.getApiKey()))
        .findFirst();
  }

  /**
   * Finds a saved meal plan that belongs to the given client.
   *
   * A plan owned by a different client is treated as not found, so one
   * client cannot learn whether another client's plan ID exists.
   *
   * @param clientId   the ID of the client that must own the plan
   * @param mealPlanId the ID of the meal plan to find
   * @return the meal plan, or empty if the client has no plan with that ID
   * @throws IOException if the meal plans file cannot be read
   */
  public Optional<MealPlan> findMealPlan(
      final String clientId, final String mealPlanId) throws IOException {
    if (clientId == null || mealPlanId == null) {
      return Optional.empty();
    }
    List<MealPlan> mealPlans = objectMapper.readValue(
        storageService.readFile(MEAL_PLANS_FILE),
        new TypeReference<>() {
        });
    return mealPlans.stream()
        .filter(plan -> clientId.equals(plan.getClientId()))
        .filter(plan -> mealPlanId.equals(plan.getId()))
        .findFirst();
  }

  /**
   * Registers a new client with a generated client ID and API key.
   *
   * Synchronized so that two concurrent requests cannot both pass the
   * duplicate-name check before either one writes the clients file.
   *
   * @param name the client name; surrounding whitespace is trimmed
   * @return the stored client, including its generated ID and API key
   * @throws IllegalArgumentException if the name is null or blank
   * @throws DuplicateClientException if the name is already registered,
   *                                  compared case-insensitively
   * @throws IOException              if the clients file cannot be read or
   *                                  written
   */
  public synchronized Client registerClient(final String name)
      throws IOException {
    if (name == null || name.isBlank()) {
      throw new IllegalArgumentException("name must not be blank");
    }
    String trimmedName = name.trim();

    List<Client> clients = readClients();
    boolean nameTaken = clients.stream()
        .map(Client::getName)
        .anyMatch(existing -> existing != null
            && existing.trim().equalsIgnoreCase(trimmedName));
    if (nameTaken) {
      throw new DuplicateClientException(trimmedName);
    }

    Client client = new Client(
        UUID.randomUUID().toString(),
        trimmedName,
        UUID.randomUUID().toString());
    clients.add(client);
    storageService.writeFile(
        CLIENTS_FILE,
        objectMapper.writerWithDefaultPrettyPrinter()
            .writeValueAsString(clients));
    return client;
  }

  /**
   * Deletes a client's mealplan by ID.
   *
   * @param clientId   the client ID
   * @param mealplanId the mealplan ID
   * @return true if deleted
   * @throws IOException if an I/O error occurs
   */
  public boolean deleteMealplan(
      final String clientId, final String mealplanId) throws IOException {
    List<MealPlan> mealplans = readList(
        "mealplans.json", new TypeReference<>() {
        });

    boolean removed = mealplans
        .removeIf(mealplan -> mealplan.getClientId()
            .equals(clientId) && mealplan.getId().equals(mealplanId));

    if (removed) {
      writeList("mealplans.json", mealplans);
    }

    return removed;
  }

  /**
   * Replace one recipe in a saved meal plan.
   *
   * @param clientId   the client ID
   * @param mealplanId the mealplan ID
   * @param req        the request including day, mealtype, and recipe id
   * @return updated mealplan with one changed recipe
   * @throws IllegalArgumentException if the request is invalid
   * @throws NoSuchElementException   if the recipe constraints are violated
   * @throws IOException              if the catalog file cannot be read
   */
  public MealPlan updateMealplan(final String clientId, final String mealplanId,
      final UpdateMealplanRequest req) throws IOException {

    // ensuring inputs are valid
    if (req == null || req.getDay() == null
        || req.getMealtype() == null || req.getRecipeId() == null
        || req.getRecipeId().isBlank()) {
      throw new IllegalArgumentException(
          "valid day, meal type, recipe id, and recipe request are required");
    }
    // read list of mealplans
    List<MealPlan> mealplans = readList("mealplans.json",
        new TypeReference<>() {
        });

    // use client id and mealplan id to find specific mealplan
    MealPlan mealplan = mealplans.stream()
        .filter(plan -> plan.getClientId().equals(clientId))
        .filter(plan -> plan.getId().equals(mealplanId))
        .findFirst()
        .orElse(null);
    if (mealplan == null) {
      return null;
    }

    // read recipes list
    List<CatalogRecipe> recipes = readList("food_recipes.json",
        new TypeReference<>() {
        });
    // get new recipe
    CatalogRecipe newRecipe = recipes.stream()
        .filter(recipe -> req.getRecipeId().equals(recipe.getId()))
        .findFirst().orElse(null);

    if (newRecipe == null) {
      throw new IllegalArgumentException("unknown or invalid recipe id");
    }

    // get days and meals of mealplan (schedule)
    List<PlannedDay> origSchedule = mealplan.getSchedule();
    int dayIndex = -1;
    // ensure requested day exists in mealplan schedule
    for (int i = 0; i < origSchedule.size(); i++) {
      if (origSchedule.get(i).day() == req.getDay()) {
        dayIndex = i;
        break;
      }
    }

    if (dayIndex == -1) {
      throw new IllegalArgumentException("chosen day isn't in this meal plan");
    }
    // ensure we're getting recipe to fit accurate mealtype
    if (!req.getMealtype().name().equalsIgnoreCase(newRecipe.getCourse())) {
      throw new IllegalArgumentException("recipe meal types don't match");
    }

    // calculate calories
    Nutrients newRecNutrients = nutritionFor(newRecipe);
    BigDecimal newRecCal = newRecNutrients.kcal();

    PlannedDay newRecDay = origSchedule.get(dayIndex);
    BigDecimal newCals = newRecCal;

    // going through each meal in a mealplan and adding cals
    for (PlanningRecipe origRec : newRecDay.meals()) {
      if (origRec.mealType() != req.getMealtype()) {
        newCals = newCals.add(origRec.calories());
      }
    }

    // allergen constraint check
    if (!AllergenChecker.isFreeOf(newRecipe.ingredientList(),
        valueOrEmpty(mealplan.getAllergens()))) {
      throw new NoSuchElementException("recipe violates allergens constraint");
    }
    // diet constraint check
    if (!DietChecker.satisfiesAll(newRecipe,
        valueOrEmpty(mealplan.getDiet()))) {
      throw new NoSuchElementException("recipe violates diet constraint");
    }
    // maxpreptime constraint check
    if (newRecipe.getTotalTimeMins() > mealplan.getMaxPrepTimeMins()) {
      throw new NoSuchElementException(
          "recipe violates max prep time constraint");
    }
    // calories check
    BigDecimal maxDailyCalories = BigDecimal.valueOf(mealplan.getMaxCalories());
    if (newCals.compareTo(maxDailyCalories) > 0) {
      throw new NoSuchElementException("recipe violates calorie constraint");
    }

    // checking 3 day no repeat
    // start and end day max and min
    // based on which day user is updating and the mealplan schedule
    int start = Math.max(0, dayIndex - 2);
    int end = Math.min(origSchedule.size() - 1, dayIndex + 2);

    // going through day indices
    for (int i = start; i <= end; i++) {
      // first day of 3-day check
      PlannedDay dayToCheck = origSchedule.get(i);
      // checking through recipes in this day
      for (PlanningRecipe origRec : dayToCheck.meals()) {
        // skip recipe we're replacing
        if (i == dayIndex && origRec.mealType() == req.getMealtype()) {
          continue;
        }
        // check that new recipe id isn't repeated in that day
        if (req.getRecipeId().equals(origRec.sourceRecipeId())) {
          throw new NoSuchElementException(
              "recipe violates 3-day no-repeat constraint");
        }
      }
    }

    // establishing new recipe
    PlanningRecipe newPlannedRecipe = PlanningRecipe.fromCatalog(newRecipe,
        req.getMealtype(), newRecNutrients);
    List<PlannedDay> schedule = mealplan.getSchedule();
    PlannedDay schedDay = schedule.get(dayIndex);
    PlannedDay updatedDay;

    // based on mealtype, determine how new planned day will look like
    switch (req.getMealtype()) {
      case MealType.BREAKFAST:
        updatedDay = new PlannedDay(req.getDay(), newPlannedRecipe,
            schedDay.lunch(), schedDay.dinner());
        break;
      case MealType.LUNCH:
        updatedDay = new PlannedDay(req.getDay(), schedDay.breakfast(),
            newPlannedRecipe, schedDay.dinner());
        break;
      case MealType.DINNER:
        updatedDay = new PlannedDay(req.getDay(), schedDay.breakfast(),
            schedDay.lunch(), newPlannedRecipe);
        break;
      default:
        throw new IOException(": no valid mealtype given");
    }

    schedule.set(dayIndex, updatedDay);
    mealplan.setSchedule(schedule);
    writeList("mealplans.json", mealplans);

    return mealplan;
  }

  /**
   * Reads all registered clients from storage.
   *
   * @return a mutable list of clients
   * @throws IOException if the clients file cannot be read
   */
  private List<Client> readClients() throws IOException {
    List<Client> clients = objectMapper.readValue(
        storageService.readFile(CLIENTS_FILE), new TypeReference<>() {
        });
    return new ArrayList<>(clients);
  }

  /**
   * Finds the catalog recipe that best matches the given constraints.
   *
   * A candidate must match the meal type (ignoring case), take at most
   * max_prep_time_mins, contain none of the allergens, have an estimated
   * energy of at most max_calories per serving and satisfy every diet.
   * Recipes with a missing (zero) total time are skipped. Among the
   * candidates, the one with the shortest total time wins; ties go to the
   * recipe whose calories are closest to max_calories, then to the lowest
   * recipe ID. Calories are estimates (see NutritionService).
   *
   * @param request the recipe constraints
   * @return the best matching recipe, or empty if no recipe matches
   * @throws IllegalArgumentException if the request is invalid
   * @throws IOException              if the catalog file cannot be read
   */
  public Optional<CatalogRecipe> findRecipe(final FindRecipeRequest request)
      throws IOException {
    validateFindRecipeRequest(request);
    return findRecipe(request, Set.of());
  }

  /**
   * Finds the best matching catalog recipe that is not already in the
   * client's recipe library, so repeated calls with the same constraints
   * return new recipes. The constraints and ordering are the same as
   * {@link #findRecipe(FindRecipeRequest)}. Nothing is saved: a client adds
   * a recipe to its library with {@link #saveRecipeToLibrary}.
   *
   * @param clientId the ID of the client whose library is skipped
   * @param request  the recipe constraints
   * @return the best matching recipe that is not in the library, or empty
   *         if every matching recipe is already saved or none matches
   * @throws IllegalArgumentException if the request is invalid
   * @throws IOException              if the catalog or library file cannot
   *                                  be read
   */
  public Optional<CatalogRecipe> findRecipe(final String clientId,
      final FindRecipeRequest request) throws IOException {
    validateFindRecipeRequest(request);
    return findRecipe(request, savedRecipeIds(clientId));
  }

  /**
   * Returns the catalog IDs saved in a client's recipe library.
   *
   * @param clientId the client ID
   * @return the saved catalog IDs, empty if the client has no library
   * @throws IOException if the library file cannot be read
   */
  private Set<String> savedRecipeIds(final String clientId)
      throws IOException {
    List<ClientLibrary> libraries = readList(
        LIBRARY_FILE, new TypeReference<List<ClientLibrary>>() { });
    Set<String> saved = new HashSet<>();
    if (libraries == null) {
      return saved;
    }
    for (ClientLibrary library : libraries) {
      if (library != null && clientId.equals(library.getClientId())) {
        saved.addAll(valueOrEmpty(library.getCatalogIds()));
      }
    }
    return saved;
  }

  /**
   * Finds the best matching catalog recipe, skipping the given IDs.
   *
   * @param request    the validated recipe constraints
   * @param excludedIds catalog IDs that must not be returned
   * @return the best matching recipe, or empty if no recipe matches
   * @throws IOException if the catalog file cannot be read
   */
  private Optional<CatalogRecipe> findRecipe(final FindRecipeRequest request,
      final Set<String> excludedIds) throws IOException {
    String mealType = request.getMealType().trim();
    Integer maxPrepTimeMins = request.getMaxPrepTimeMins();
    Integer maxCalories = request.getMaxCalories();
    List<String> diets = valueOrEmpty(request.getDietTypes());
    List<String> allergens = valueOrEmpty(request.getAllergens());

    return readCatalog().stream()
        .filter(recipe -> mealType.equalsIgnoreCase(recipe.getCourse()))
        .filter(recipe -> !excludedIds.contains(recipe.getId()))
        .filter(recipe -> recipe.getTotalTimeMins() > 0)
        .filter(recipe -> maxPrepTimeMins == null
            || recipe.getTotalTimeMins() <= maxPrepTimeMins)
        .filter(recipe -> AllergenChecker.isFreeOf(recipe.ingredientList(),
            allergens))
        .map(recipe -> new Candidate(recipe, nutritionFor(recipe)))
        .filter(candidate -> maxCalories == null
            || candidate.kcal() <= maxCalories)
        .filter(candidate -> DietChecker.satisfiesAll(
            candidate.recipe(), candidate.nutrients(), diets))
        .min(Comparator
            .comparingInt((Candidate c) -> c.recipe().getTotalTimeMins())
            .thenComparingDouble(c -> maxCalories == null
                ? 0
                : maxCalories - c.kcal())
            .thenComparing(c -> c.recipe().getId()))
        .map(Candidate::recipe);
  }

  /**
   * A catalog recipe with its estimated nutrition.
   *
   * @param recipe    the catalog recipe
   * @param nutrients the recipe's estimated nutrition
   */
  private record Candidate(CatalogRecipe recipe, Nutrients nutrients) {

    /**
     * Returns the estimated kilocalories.
     *
     * @return the kilocalories
     */
    double kcal() {
      return nutrients.kcal().doubleValue();
    }
  }

  /**
   * Saves a recipe to the client's library.
   *
   * @param clientId the client ID
   * @param recipeId the recipe ID to save
   * @return the updated client library
   * @throws IllegalArgumentException if the recipe is not found in the catalog
   *                                  or it is saved in the clients library
   * @throws IOException              if a storage file cannot be read or
   *                                  written
   */
  public ClientLibrary saveRecipeToLibrary(
      final String clientId, final String recipeId) throws IOException {
    CatalogRecipe selectedRecipe = readList(
        CATALOG_FILE, new TypeReference<List<CatalogRecipe>>() {
        })
        .stream().filter(r -> recipeId.equals(r.getId()))
        .findFirst()
        .orElse(null);

    if (selectedRecipe == null) {
      throw new IllegalArgumentException(
          "The recipe that was requested was not found.");
    }
    List<ClientLibrary> libraries = readClientLibraries();

    ClientLibrary clientLibrary = libraries.stream()
        .filter(l -> clientId.equals(l.getClientId()))
        .findFirst()
        .orElse(null);

    if (clientLibrary == null) {
      clientLibrary = new ClientLibrary(clientId, new ArrayList<>());
      libraries.add(clientLibrary);
    } else if (clientLibrary.getCatalogIds().stream()
        .anyMatch(recipeId::equals)) {
      throw new IllegalArgumentException(
          "The recipe is already added to the list.");
    }

    clientLibrary.getCatalogIds().add(recipeId);
    writeList(LIBRARY_FILE, libraries);
    return clientLibrary;
  }

  /**
   * Gives lists of recipes saved by a client.
   *
   * @param clientId the requesting client id
   * @return saved recipes from client
   * @throws IOException if writing and reading files causes an error
   */

  public List<CatalogRecipe> listRecipesInLibrary(
          final String clientId) throws IOException {
    List<ClientLibrary> libraries = readClientLibraries();

    ClientLibrary clientLibrary = libraries.stream()
            .filter(l -> clientId.equals(l.getClientId()))
            .findFirst().orElse(null);
    if (clientLibrary == null) {
      return Collections.emptyList();
    }
    List<String> catalogsInLibrary = clientLibrary.getCatalogIds();

    if (catalogsInLibrary.isEmpty()) {
      return Collections.emptyList();
    }

    List<CatalogRecipe> catalogRecipes = readCatalog();

    return catalogRecipes.stream()
            .filter(r -> catalogsInLibrary.contains(r.getId())).toList();
  }
  /**
   * Removes a recipe from the client's library.
   *
   * @param clientId the client ID
   * @param recipeId the potential removable recipe
   * @return the removed catalog recipe
   * @throws IllegalArgumentException if the client has no library or the
   *                                  recipe is not in the library
   * @throws IOException if writing and reading files causes an error
   */
  public CatalogRecipe removeRecipeFromLibrary(
      final String clientId,
      final String recipeId) throws IOException {
    List<CatalogRecipe> catalog = readCatalog();
    CatalogRecipe removed = catalog.stream()
        .filter(r -> recipeId.equals(r.getId()))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException(
            "The recipe was not found."));

    List<ClientLibrary> libraries = readClientLibraries();
    ClientLibrary clientLibrary = libraries.stream()
        .filter(l -> clientId.equals(l.getClientId()))
        .findFirst().orElse(null);

    if (clientLibrary == null
        || !clientLibrary.getCatalogIds().contains(recipeId)) {
      throw new IllegalArgumentException(
          "The client library does not have this recipe in it.");
    }

    clientLibrary.getCatalogIds().remove(recipeId);
    writeList(LIBRARY_FILE, libraries);
    return removed;
  }

  /**
   * Checks that a find-recipe request is complete and uses supported tags.
   *
   * @param request the recipe constraints
   * @throws IllegalArgumentException if the request is invalid
   */
  private void validateFindRecipeRequest(final FindRecipeRequest request) {
    if (request == null) {
      throw new IllegalArgumentException("a JSON request body is required");
    }
    if (request.getMealType() == null || request.getMealType().isBlank()) {
      throw new IllegalArgumentException("meal_type is required");
    }
    requirePositive(request.getMaxCalories(), "max_calories");
    requirePositive(request.getMaxPrepTimeMins(), "max_prep_time_mins");
    // Null tags are checked first: Set.of(...).contains(null) throws.
    for (String diet : valueOrEmpty(request.getDietTypes())) {
      if (diet == null || !DietChecker.supportedDiets().contains(diet)) {
        throw new IllegalArgumentException("unsupported diet_type: " + diet);
      }
    }
    for (String allergen : valueOrEmpty(request.getAllergens())) {
      if (allergen == null
          || !AllergenChecker.supportedAllergens().contains(allergen)) {
        throw new IllegalArgumentException(
            "unsupported allergen: " + allergen);
      }
    }
  }

  /**
   * Checks that an optional number is positive when it is given.
   *
   * @param value the number, may be null
   * @param field the request field name, used in the error message
   * @throws IllegalArgumentException if the number is zero or negative
   */
  private static void requirePositive(final Integer value, final String field) {
    if (value != null && value <= 0) {
      throw new IllegalArgumentException(field + " must be positive");
    }
  }

  /**
   * Returns the list, or an empty list if it is null.
   *
   * @param values the list, may be null
   * @return the list, or an empty list
   */
  private static List<String> valueOrEmpty(final List<String> values) {
    return values == null ? List.of() : values;
  }

  /**
   * Reads all recipes from the catalog file.
   *
   * @return the catalog recipes
   * @throws IOException if the catalog file cannot be read
   */
  private List<CatalogRecipe> readCatalog() throws IOException {
    return objectMapper.readValue(
        storageService.readFile(CATALOG_FILE), new TypeReference<>() {
        });
  }
  private List<ClientLibrary> readClientLibraries() throws IOException {
    return objectMapper.readValue(
            storageService.readFile(LIBRARY_FILE), new TypeReference<>() { }
    );
  }
}
