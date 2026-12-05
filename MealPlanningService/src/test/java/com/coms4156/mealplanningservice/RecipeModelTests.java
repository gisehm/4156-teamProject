package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.CreateClientRequest;
import com.coms4156.mealplanningservice.model.FindRecipeRequest;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for the client registration and find-recipe models. */
class RecipeModelTests {

  @Test
  void createClientRequestStartsEmptyAndStoresName() {
    CreateClientRequest request = new CreateClientRequest();
    assertNull(request.getName());

    request.setName("Mary");

    assertEquals("Mary", request.getName());
  }

  @Test
  void findRecipeRequestStartsEmpty() {
    FindRecipeRequest request = new FindRecipeRequest();

    assertNull(request.getMealType());
    assertNull(request.getMaxCalories());
    assertNull(request.getDietTypes());
    assertNull(request.getAllergens());
    assertNull(request.getMaxPrepTimeMins());
  }

  @Test
  void findRecipeRequestSettersStoreEachField() {
    FindRecipeRequest request = new FindRecipeRequest();

    request.setMealType("dinner");
    request.setMaxCalories(500);
    request.setDietTypes(List.of("vegan"));
    request.setAllergens(List.of("soy"));
    request.setMaxPrepTimeMins(25);

    assertEquals("dinner", request.getMealType());
    assertEquals(500, request.getMaxCalories());
    assertEquals(List.of("vegan"), request.getDietTypes());
    assertEquals(List.of("soy"), request.getAllergens());
    assertEquals(25, request.getMaxPrepTimeMins());
  }

  @Test
  void catalogRecipeStoresIngredientsAndInstructions() {
    CatalogRecipe recipe = new CatalogRecipe();

    recipe.setIngredients("Rice|Dal");
    recipe.setInstructions("Boil the rice.");

    assertEquals("Rice|Dal", recipe.getIngredients());
    assertEquals("Boil the rice.", recipe.getInstructions());
    assertEquals(List.of("Rice", "Dal"), recipe.ingredientList());
  }
}
