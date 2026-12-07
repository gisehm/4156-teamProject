package com.coms4156.mealplanningservice.controller;

import com.coms4156.mealplanningservice.mealplan.UpdateMealplanRequest;
import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.Client;
import com.coms4156.mealplanningservice.model.ClientLibrary;
import com.coms4156.mealplanningservice.model.ClientResponse;
import com.coms4156.mealplanningservice.model.CreateClientRequest;
import com.coms4156.mealplanningservice.model.FindRecipeRequest;
import com.coms4156.mealplanningservice.model.RecipeResponse;
import com.coms4156.mealplanningservice.model.MealPlan;
import com.coms4156.mealplanningservice.service.DuplicateClientException;
import com.coms4156.mealplanningservice.service.MealPlanningService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST controller for the Meal Planning Service. */
@RestController
@RequestMapping("/v1")
public final class ApiController {

  /** The meal planning service. */
  private final MealPlanningService mealPlanningService;

  /**
   * Creates a new ApiController with the meal planning service.
   *
   * @param mealPlanningService the meal planning service
   */
  public ApiController(final MealPlanningService mealPlanningService) {
    this.mealPlanningService = mealPlanningService;
  }

  /**
   * Registers a new client. This is the only endpoint that does not require
   * an X-API-Key header.
   *
   * @param request the request body containing the client name
   * @return 201 with client_id, name and api_key; 400 if the name is missing
   *         or blank; 409 if the name is already registered
   * @throws IOException if the clients file cannot be read or written,
   *                     which Spring maps to 500
   */
  @PostMapping("/clients")
  public ResponseEntity<?> registerClient(
      @RequestBody(required = false) final CreateClientRequest request)
      throws IOException {
    if (request == null
        || request.getName() == null
        || request.getName().isBlank()) {
      return ResponseEntity.badRequest()
          .body(Map.of("error", "name is required and must not be blank"));
    }
    try {
      Client client = mealPlanningService.registerClient(request.getName());
      return ResponseEntity.status(HttpStatus.CREATED)
          .body(ClientResponse.from(client));
    } catch (DuplicateClientException e) {
      return ResponseEntity.status(HttpStatus.CONFLICT)
          .body(Map.of("error", e.getMessage()));
    }
  }

  /**
   * Retrieves a saved meal plan. The API key must belong to the client in
   * the path, and the plan must belong to that client.
   *
   * @param apiKey     the X-API-Key header value
   * @param clientId   the ID of the client that owns the meal plan
   * @param mealPlanId the ID of the meal plan to retrieve
   * @return 200 with the meal plan; 401 if the API key is missing or
   *         unknown; 403 if the key belongs to a different client; 404 if this
   *         client has no meal plan with that ID
   * @throws IOException if a storage file cannot be read, which Spring maps
   *                     to 500
   */
  @GetMapping("/clients/{client_id}/mealplan/{mealplan_id}")
  public ResponseEntity<?> getMealPlan(
      @RequestHeader(value = "X-API-Key", required = false) final String apiKey,
      @PathVariable("client_id") final String clientId,
      @PathVariable("mealplan_id") final String mealPlanId)
      throws IOException {
    Optional<Client> caller = mealPlanningService.authenticate(apiKey);
    if (caller.isEmpty()) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(Map.of("error", "a valid X-API-Key header is required"));
    }
    if (!clientId.equals(caller.get().getId())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN)
          .body(Map.of("error", "this API key cannot access that client"));
    }
    return mealPlanningService.findMealPlan(clientId, mealPlanId)
        .<ResponseEntity<?>>map(ResponseEntity::ok)
        .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(Map.of("error", "meal plan not found")));
  }

  /**
   * Finds the catalog recipe that best matches the client's constraints.
   * The API key must belong to the client in the path. Recipes already in
   * the client's library are skipped, so repeated calls return new recipes.
   * The recipe is returned with its estimated nutrition and is not saved;
   * the client saves it with POST /v1/clients/{client_id}/recipes/{recipe_id}.
   *
   * @param apiKey   the X-API-Key header value
   * @param clientId the ID of the client making the request
   * @param request  the recipe constraints
   * @return 200 with the recipe; 400 if the request is invalid; 401 if the
   *         API key is missing or unknown; 403 if the key belongs to a
   *         different client; 404 if no recipe matches or every match is
   *         already in the library
   * @throws IOException if a storage file cannot be read, which Spring maps
   *                     to 500
   */
  @PostMapping("/clients/{client_id}/recipes")
  public ResponseEntity<?> findRecipe(
      @RequestHeader(value = "X-API-Key", required = false) final String apiKey,
      @PathVariable("client_id") final String clientId,
      @RequestBody(required = false) final FindRecipeRequest request)
      throws IOException {
    Optional<Client> caller = mealPlanningService.authenticate(apiKey);
    if (caller.isEmpty()) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(Map.of("error", "a valid X-API-Key header is required"));
    }
    if (!clientId.equals(caller.get().getId())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN)
          .body(Map.of("error", "this API key cannot access that client"));
    }
    try {
      return mealPlanningService.findRecipe(clientId, request)
          .<ResponseEntity<?>>map(recipe -> ResponseEntity
              .ok(RecipeResponse.from(recipe,
                  mealPlanningService.nutritionFor(recipe))))
          .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
              .body(Map.of("error", "no recipe matches the constraints")));
    } catch (IllegalArgumentException e) {
      return ResponseEntity.badRequest()
          .body(Map.of("error", e.getMessage()));
    }
  }

  /**
   * List Recipes in a Client's Library.
   *
   * @param clientId the client ID
   * @param apiKey the API key
   * @return the recipes in the clients' library
   * @throws IOException if an I/O error occurs
   */
  @GetMapping("/clients/{client_id}/recipes")
  public ResponseEntity<?> listRecipesFromClientLibrary(
    @RequestHeader(value = "X-API-Key", required = false) final String apiKey,
    @PathVariable("client_id") final String clientId) throws IOException {
    Optional<Client> caller = mealPlanningService.authenticate(apiKey);
    if (caller.isEmpty()) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
              .body(Map.of("error", "a valid X-API-Key header is required"));
    }
    if (!clientId.equals(caller.get().getId())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN)
              .body(Map.of("error", "this API key cannot access that client"));
    }
    List<CatalogRecipe> recipes = mealPlanningService
            .listRecipesInLibrary(clientId);

    return ResponseEntity.ok(recipes);
  }

  /**
   * Saves a recipe to the client's library.
   *
   * @param recipeId the recipe ID
   * @param clientId the client ID
   * @param apiKey   the API key
   * @return the library of the client
   * @throws IOException if an I/O error occurs
   */
  @PostMapping("/clients/{client_id}/recipes/{recipe_id}")
  public ResponseEntity<?> saveRecipeToClientLibrary(
      @RequestHeader(value = "X-API-Key", required = false) final String apiKey,
      @PathVariable("client_id") final String clientId,
      @PathVariable("recipe_id") final String recipeId) throws IOException {
    Optional<Client> caller = mealPlanningService.authenticate(apiKey);
    if (caller.isEmpty()) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(Map.of("error", "a valid X-API-Key header is required"));
    }
    if (!clientId.equals(caller.get().getId())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN)
          .body(Map.of("error", "this API key cannot access that client"));
    }
    try {
      ClientLibrary clientLibrary = mealPlanningService
          .saveRecipeToLibrary(clientId, recipeId);
      return ResponseEntity.status(HttpStatus.OK).body(clientLibrary);
    } catch (IllegalArgumentException e) {
      String msg = e.getMessage();
      if (msg != null && msg.contains("already added")) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
            .body(Map.of("error", msg));
      }
      return ResponseEntity.status(HttpStatus.NOT_FOUND)
          .body(Map.of("error", msg));
    }
  }

  /**
   * Removes a recipe from the client's library.
   *
   * @param recipeId the recipe ID
   * @param clientId the client ID
   * @param apiKey   the API key
   * @return the removed recipe
   * @throws IOException if an I/O error occurs
   */
  @DeleteMapping("/clients/{client_id}/recipes/{recipe_id}")
  public ResponseEntity<?> removeRecipeFromClientLibrary(
      @RequestHeader(value = "X-API-Key", required = false) final String apiKey,
      @PathVariable("client_id") final String clientId,
      @PathVariable("recipe_id") final String recipeId) throws IOException {
    Optional<Client> caller = mealPlanningService.authenticate(apiKey);
    if (caller.isEmpty()) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
              .body(Map.of("error", "a valid X-API-Key header is required"));
    }
    if (!clientId.equals(caller.get().getId())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN)
              .body(Map.of("error", "this API key cannot access that client"));
    }
    try {
      CatalogRecipe removed = mealPlanningService
          .removeRecipeFromLibrary(clientId, recipeId);
      return ResponseEntity.ok(removed);
    } catch (IllegalArgumentException e) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND)
              .body(Map.of("error", e.getMessage()));
    }
  }

  /**
   * Deletes a client's mealplan by ID.
   * 
   * @param apiKey     the API key
   * @param clientId   the client ID
   * @param mealplanId the mealplan ID
   * @return the delete request response
   * @throws IOException if an I/O error occurs
   */
  @DeleteMapping("/clients/{client_id}/mealplan/{mealplan_id}")
  public ResponseEntity<?> deleteMealPlan(
      @RequestHeader(value = "X-API-Key", required = false) final String apiKey,
      @PathVariable("client_id") final String clientId,
      @PathVariable("mealplan_id") final String mealplanId) throws IOException {

    Optional<Client> caller = mealPlanningService.authenticate(apiKey);
    if (caller.isEmpty()) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(Map.of("error", "a valid X-API-Key header is required"));
    }
    if (!clientId.equals(caller.get().getId())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN)
          .body(Map.of("error", "this API key cannot access that client"));
    }

    boolean deleted = mealPlanningService.deleteMealplan(clientId, mealplanId);

    if (!deleted) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND)
          .body(Map.of("error", "meal plan not found"));
    }
    return ResponseEntity.noContent().build();
  }

  /**
   * Updates one recipe in a meal plan.
   *
   * @param apiKey     the API key
   * @param clientId   the client ID
   * @param mealplanId the mealplan ID
   * @param request    the update mealplan request body
   * @return the updated meal plan
   * @throws IOException if an I/O error occurs
   */
  @PatchMapping("/clients/{client_id}/mealplan/{mealplan_id}")
  public ResponseEntity<?> updateMealPlan(
      @RequestHeader(value = "X-API-Key", required = false) final String apiKey,
      @PathVariable("client_id") final String clientId,
      @PathVariable("mealplan_id") final String mealplanId,
      @RequestBody(required = false) final UpdateMealplanRequest request)
      throws IOException {
    Optional<Client> caller = mealPlanningService.authenticate(apiKey);
    if (caller.isEmpty()) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(Map.of("error", "a valid X-API-Key header is required"));
    }
    if (!clientId.equals(caller.get().getId())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN)
          .body(Map.of("error", "this API key cannot access that client"));
    }
    if (request == null) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST)
          .body(Map.of("error", "valid request required"));
    }

    try {
      MealPlan mealplan = mealPlanningService
          .updateMealplan(clientId, mealplanId, request);
      if (mealplan == null) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(Map.of(
                "error", "invalid mealplan ID, could not find mealplan"));
      }
      return ResponseEntity.ok(mealplan);
    } catch (IllegalArgumentException e) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST)
          .body(Map.of("error", e.getMessage()));
    } catch (NoSuchElementException e) {
      return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
          .body(Map.of("error", e.getMessage()));
    }
  }
}
