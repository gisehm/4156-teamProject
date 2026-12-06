package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.FindRecipeRequest;
import com.coms4156.mealplanningservice.service.AllergenChecker;
import com.coms4156.mealplanningservice.service.DietChecker;
import com.coms4156.mealplanningservice.service.MealPlanningService;
import com.coms4156.mealplanningservice.service.StorageService;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Unit tests for MealPlanningService.findRecipe, with storage mocked. */
@ExtendWith(MockitoExtension.class)
class FindRecipeServiceTests {

  /** A small recipe catalog that covers each filter case. */
  private static final String CATALOG_JSON = "["
      + recipeJson("L-slow", "Lunch", "Vegetarian", 45, "Rice|Dal")
      + "," + recipeJson("L-peanut", "Lunch", "Vegetarian", 10,
          "Poha|Peanuts")
      + "," + recipeJson("L-chicken", "Lunch", "Non Vegeterian", 15,
          "Rice|Chicken")
      + "," + recipeJson("L-veg", "Lunch", "Vegetarian", 20, "Rice|Paneer")
      + "," + recipeJson("L-zero", "Lunch", "Vegetarian", 0, "Bread")
      + "," + recipeJson("D-fast", "Dinner", "Vegetarian", 5, "Soup")
      + "]";

  /** Mocked storage that serves the recipe catalog. */
  @Mock private StorageService storageService;

  /** The service under test. */
  private MealPlanningService service;

  private static String recipeJson(
      final String id, final String course, final String diet,
      final int totalTime, final String ingredients) {
    return "{\"id\":\"" + id + "\",\"name\":\"" + id + " name\","
        + "\"url\":\"https://example.com/" + id + "\","
        + "\"description\":\"desc\",\"course\":\"" + course + "\","
        + "\"diet\":\"" + diet + "\",\"total_time\":" + totalTime + ","
        + "\"ingredients\":\"" + ingredients + "\","
        + "\"instructions\":\"steps\"}";
  }

  private static FindRecipeRequest lunch(
      final List<String> diets, final List<String> allergens) {
    return new FindRecipeRequest("lunch", 600, diets, allergens, 60);
  }

  @BeforeEach
  void setUp() {
    service = new MealPlanningService(storageService);
  }

  @Test
  void findRecipePicksShortestMatchingMealIgnoringCase() throws Exception {
    when(storageService.readFile("food_recipes.json"))
        .thenReturn(CATALOG_JSON);

    CatalogRecipe recipe =
        service.findRecipe(lunch(null, null)).orElseThrow();

    assertEquals("L-peanut", recipe.getId());
    assertEquals(10, recipe.getTotalTimeMins());
    assertEquals(List.of("Poha", "Peanuts"), recipe.ingredientList());
  }

  @Test
  void findRecipeSkipsAllergensDietsAndZeroTimes() throws Exception {
    when(storageService.readFile("food_recipes.json"))
        .thenReturn(CATALOG_JSON);

    CatalogRecipe recipe = service.findRecipe(
        lunch(List.of("vegetarian"), List.of("peanuts"))).orElseThrow();

    assertEquals("L-veg", recipe.getId());
  }

  @Test
  void findRecipeRespectsMaxPrepTime() throws Exception {
    when(storageService.readFile("food_recipes.json"))
        .thenReturn(CATALOG_JSON);

    // L-slow is the only vegetarian, peanut- and dairy-free lunch, and it
    // takes 45 minutes.
    FindRecipeRequest request = new FindRecipeRequest(
        "lunch", null, List.of("vegetarian"), List.of("peanuts", "dairy"), 30);

    assertTrue(service.findRecipe(request).isEmpty());
  }

  @Test
  void findRecipeReturnsEmptyForUnknownMealType() throws Exception {
    when(storageService.readFile("food_recipes.json"))
        .thenReturn(CATALOG_JSON);

    FindRecipeRequest request =
        new FindRecipeRequest("brunch", null, null, null, null);

    assertTrue(service.findRecipe(request).isEmpty());
  }

  @Test
  void findRecipeRejectsMissingMealType() {
    FindRecipeRequest request =
        new FindRecipeRequest("  ", null, null, null, null);

    assertThrows(
        IllegalArgumentException.class, () -> service.findRecipe(request));
    verifyNoInteractions(storageService);
  }

  @Test
  void findRecipeRejectsNullMealType() {
    FindRecipeRequest request =
        new FindRecipeRequest(null, null, null, null, null);

    assertThrows(
        IllegalArgumentException.class, () -> service.findRecipe(request));
    verifyNoInteractions(storageService);
  }

  @Test
  void findRecipeRejectsNullRequest() {
    assertThrows(
        IllegalArgumentException.class, () -> service.findRecipe(null));
    verifyNoInteractions(storageService);
  }

  @Test
  void findRecipeRejectsNonPositiveLimits() {
    FindRecipeRequest request =
        new FindRecipeRequest("lunch", 0, null, null, null);

    assertThrows(
        IllegalArgumentException.class, () -> service.findRecipe(request));
  }

  @Test
  void findRecipeRejectsUnsupportedTags() {
    assertThrows(IllegalArgumentException.class,
        () -> service.findRecipe(lunch(List.of("keto"), null)));
    assertThrows(IllegalArgumentException.class,
        () -> service.findRecipe(lunch(null, List.of("gluten"))));
    verifyNoInteractions(storageService);
  }

  @Test
  void findRecipeRejectsNullTags() {
    List<String> nullTag = Arrays.asList((String) null);

    assertThrows(IllegalArgumentException.class,
        () -> service.findRecipe(lunch(nullTag, null)));
    assertThrows(IllegalArgumentException.class,
        () -> service.findRecipe(lunch(null, nullTag)));
    verifyNoInteractions(storageService);
  }

  @Test
  void findRecipePropagatesStorageFailure() throws Exception {
    when(storageService.readFile("food_recipes.json"))
        .thenThrow(new IOException("disk error"));

    assertThrows(IOException.class,
        () -> service.findRecipe(lunch(null, null)));
  }

  private void givenLibraries(final String librariesJson) throws Exception {
    when(storageService.readFile("food_recipes.json"))
        .thenReturn(CATALOG_JSON);
    when(storageService.readFile("libraries.json"))
        .thenReturn(librariesJson);
  }

  @Test
  void findRecipeForClientSkipsRecipesInItsLibrary() throws Exception {
    givenLibraries("[{\"clientId\":\"client-1\","
        + "\"catalogIds\":[\"L-peanut\"]}]");

    // L-peanut (10 min) is saved, so the next shortest lunch wins.
    assertEquals("L-chicken", service.findRecipe("client-1",
        lunch(null, null)).orElseThrow().getId());
  }

  @Test
  void findRecipeForClientIgnoresOtherClientsLibraries() throws Exception {
    givenLibraries("[{\"clientId\":\"client-2\","
        + "\"catalogIds\":[\"L-peanut\"]}]");

    assertEquals("L-peanut", service.findRecipe("client-1",
        lunch(null, null)).orElseThrow().getId());
  }

  @Test
  void findRecipeForClientWithoutLibraryReturnsBestMatch() throws Exception {
    givenLibraries("[]");

    assertEquals("L-peanut", service.findRecipe("client-1",
        lunch(null, null)).orElseThrow().getId());
  }

  @Test
  void findRecipeForClientToleratesIncompleteLibraryEntries()
      throws Exception {
    givenLibraries("[null,{\"clientId\":\"client-1\"},"
        + "{\"clientId\":\"client-1\",\"catalogIds\":[\"L-peanut\"]}]");

    assertEquals("L-chicken", service.findRecipe("client-1",
        lunch(null, null)).orElseThrow().getId());
  }

  @Test
  void findRecipeForClientIsEmptyWhenEveryMatchIsSaved() throws Exception {
    givenLibraries("[{\"clientId\":\"client-1\",\"catalogIds\":"
        + "[\"L-slow\",\"L-peanut\",\"L-chicken\",\"L-veg\"]}]");

    assertTrue(service.findRecipe("client-1", lunch(null, null)).isEmpty());
  }

  @Test
  void findRecipeForClientDoesNotSaveAnything() throws Exception {
    givenLibraries("[]");

    service.findRecipe("client-1", lunch(null, null));

    verify(storageService, never()).writeFile(anyString(), anyString());
  }

  @Test
  void findRecipeForClientValidatesBeforeReadingStorage() {
    FindRecipeRequest request =
        new FindRecipeRequest(" ", null, null, null, null);

    assertThrows(IllegalArgumentException.class,
        () -> service.findRecipe("client-1", request));
    verifyNoInteractions(storageService);
  }

  @Test
  void findRecipeForClientPropagatesLibraryReadFailure() throws Exception {
    when(storageService.readFile("libraries.json"))
        .thenThrow(new IOException("disk error"));

    assertThrows(IOException.class,
        () -> service.findRecipe("client-1", lunch(null, null)));
  }

  private String findLunchId(final Integer maxPrepTimeMins) throws Exception {
    return service.findRecipe(new FindRecipeRequest(
        "lunch", null, null, null, maxPrepTimeMins))
        .map(CatalogRecipe::getId).orElse(null);
  }

  @Test
  void findRecipeTrimsMealType() throws Exception {
    when(storageService.readFile("food_recipes.json"))
        .thenReturn(CATALOG_JSON);

    assertEquals("L-peanut", service.findRecipe(new FindRecipeRequest(
        "  lunch  ", null, null, null, null)).orElseThrow().getId());
  }

  @Test
  void maxPrepTimeIncludesRecipesAtTheLimit() throws Exception {
    when(storageService.readFile("food_recipes.json"))
        .thenReturn(CATALOG_JSON);

    // L-peanut takes exactly 10 minutes.
    assertEquals("L-peanut", findLunchId(10));
  }

  @Test
  void maxPrepTimeBelowEveryRecipeFindsNothing() throws Exception {
    when(storageService.readFile("food_recipes.json"))
        .thenReturn(CATALOG_JSON);

    // One minute below the quickest lunch, and the smallest valid value.
    assertEquals(null, findLunchId(9));
    assertEquals(null, findLunchId(1));
  }

  @Test
  void findRecipeRejectsZeroOrNegativePrepTimeAndNegativeCalories() {
    for (FindRecipeRequest request : List.of(
        new FindRecipeRequest("lunch", null, null, null, 0),
        new FindRecipeRequest("lunch", null, null, null, -1),
        new FindRecipeRequest("lunch", -1, null, null, null))) {
      assertThrows(
          IllegalArgumentException.class, () -> service.findRecipe(request));
    }
    verifyNoInteractions(storageService);
  }

  @Test
  void emptyDietAndAllergenListsDoNotFilter() throws Exception {
    when(storageService.readFile("food_recipes.json"))
        .thenReturn(CATALOG_JSON);

    assertEquals("L-peanut", service.findRecipe(
        lunch(List.of(), List.of())).orElseThrow().getId());
  }

  @Test
  void dietAndAllergenTagsAreCaseSensitive() {
    assertThrows(IllegalArgumentException.class,
        () -> service.findRecipe(lunch(List.of("Vegetarian"), null)));
    assertThrows(IllegalArgumentException.class,
        () -> service.findRecipe(lunch(null, List.of("Peanuts"))));
    verifyNoInteractions(storageService);
  }

  @Test
  void everySupportedDietAndAllergenIsAccepted() throws Exception {
    when(storageService.readFile("food_recipes.json"))
        .thenReturn(CATALOG_JSON);

    for (String diet : DietChecker.supportedDiets()) {
      assertDoesNotThrow(
          () -> service.findRecipe(lunch(List.of(diet), null)), diet);
    }
    for (String allergen : AllergenChecker.supportedAllergens()) {
      assertDoesNotThrow(
          () -> service.findRecipe(lunch(null, List.of(allergen))), allergen);
    }
  }
}
