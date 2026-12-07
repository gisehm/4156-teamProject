package com.coms4156.mealplanningservice;

import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.ClientLibrary;
import com.coms4156.mealplanningservice.service.MealPlanningService;
import com.coms4156.mealplanningservice.mealplan.MealType;
import com.coms4156.mealplanningservice.mealplan.UpdateMealplanRequest;
import com.coms4156.mealplanningservice.model.MealPlan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import java.util.NoSuchElementException;

import java.time.DayOfWeek;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestConfig.class)
class MealPlanningServiceUnitTests {

    /** MealPlanningService instance to use for testing. */
    @Autowired
    private MealPlanningService service;

    /** Local storage implementation supplied by the test configuration. */
    @Autowired
    private LocalStorageService localStorageService;

    /** Isolated storage location recreated for every test. */
    @TempDir
    private Path tempDir;

    @BeforeEach
    void setUp() throws Exception {
        Files.writeString(
            tempDir.resolve("clients.json"),
            "[{\"id\":\"client-1\",\"name\":\"John\",\"apiKey\":\"valid-key\""
                    + "}]");
        Files.writeString(
            tempDir.resolve("food_recipes.json"),
            "[{\"id\":\"recipe-1\",\"name\":\"name-1\",\"url\":\"food.com\","
                + "\"description\":\"info\",\"course\":\"Breakfast\","
                + "\"diet\":\"Vegetarian\",\"total_time\":30,"
                + "\"ingredients\":\"Onions|Ginger|Garlic\","
                + "\"instructions\":\"steps\"},"
                + "{\"id\":\"recipe-allergen\","
                + "\"name\":\"name-1\",\"url\":\"food.com\","
                + "\"description\":\"info\",\"course\":\"Breakfast\","
                + "\"diet\":\"Vegetarian\",\"total_time\":30,"
                + "\"ingredients\":\"Onions|Ginger|Garlic|Peanuts\","
                + "\"instructions\":\"steps\"},"
                + "{\"id\":\"recipe-2\","
                + "\"name\":\"name-2\",\"url\":\"food.com\","
                + "\"description\":\"info\",\"course\":\"Lunch\","
                + "\"diet\":\"Vegetarian\",\"total_time\":30,"
                + "\"ingredients\":\"Onions|Ginger|Garlic\","
                + "\"instructions\":\"steps\"},"
                + "{\"id\":\"recipe-diet\","
                + "\"name\":\"name-2\",\"url\":\"food.com\","
                + "\"description\":\"info\",\"course\":\"Lunch\","
                + "\"diet\":\"\",\"total_time\":30,"
                + "\"ingredients\":\"Onions|Ginger|Garlic|Chicken\","
                + "\"instructions\":\"steps\"},"
                + "{\"id\":\"recipe-3\","
                + "\"name\":\"name-3\",\"url\":\"food.com\","
                + "\"description\":\"info\",\"course\":\"Dinner\","
                + "\"diet\":\"Vegetarian\",\"total_time\":30,"
                + "\"ingredients\":\"Onions|Ginger|Garlic\","
                + "\"instructions\":\"steps\"},"
                + "{\"id\":\"recipe-calories\","
                + "\"name\":\"name-3\",\"url\":\"food.com\","
                + "\"description\":\"info\",\"course\":\"Dinner\","
                + "\"diet\":\"Vegetarian\",\"total_time\":30,"
                + "\"ingredients\":\"Chicken|Chicken|Chicken|Chicken|Chicken\","
                + "\"instructions\":\"steps\"},"
                + "{\"id\":\"recipe-maxtime\","
                + "\"name\":\"name-3\",\"url\":\"food.com\","
                + "\"description\":\"info\",\"course\":\"Dinner\","
                + "\"diet\":\"Vegetarian\",\"total_time\":50,"
                + "\"ingredients\":\"Onions|Ginger|Garlic\","
                + "\"instructions\":\"steps\"}]");
        Files.writeString(
            tempDir.resolve("mealplans.json"),
            "[{\"id\":\"plan-1\",\"clientId\":\"client-1\","
                + "\"timeFrame\":\"week\", \"diet\":[\"vegetarian\"],"
                + "\"allergens\":[\"peanuts\"],\"maxCalories\":1800,"
                + "\"maxPrepTimeMins\":40,\"schedule\":[{\"day\":\"MONDAY\","
                + "\"breakfast\":{\"sourceRecipeId\":\"recipe-4\","
                + "\"mealType\":\"BREAKFAST\",\"calories\":400,"
                + "\"totalTimeMinutes\":10},\"lunch\":{\"sourceRecipeId\":"
                + "\"recipe-5\",\"mealType\":\"LUNCH\", \"calories\":600,"
                + "\"totalTimeMinutes\":20}, \"dinner\":{\"sourceRecipeId\":"
                + "\"recipe-6\",\"mealType\":\"DINNER\", \"calories\":700,"
                + "\"totalTimeMinutes\":30}}]}, {\"id\":\"plan-2\","
                + "\"clientId\":\"client-2\",\"timeFrame\":\"day\","
                + "\"schedule\":[]}]");

        Files.writeString(
            tempDir.resolve("libraries.json"),
            "[{\"clientId\":\"client-1\",\"catalogIds\":[\"recipe-1\"]}]");

        localStorageService.setDirectory(tempDir);
    }

    @Test
    void testDeleteMealplan() throws Exception {
        // delete mealplan with valid id
        boolean deleteMealplan1 = service.deleteMealplan("client-1", "plan-1");

        assertEquals(true, deleteMealplan1);

        // delete mealplan with invalid client id
        boolean deleteMealplan2 = service.deleteMealplan("client-2", "plan-1");

        assertEquals(false, deleteMealplan2);

        // delete mealplan with invalid mealplan id
        boolean deleteMealplan3 = service.deleteMealplan("client-1", "plan-2");

        assertEquals(false, deleteMealplan3);
    }

    @Test
    void testUpdateMealplan() throws Exception {
        // successfully replace breakfast recipe in a mealplan
        UpdateMealplanRequest request1 = new UpdateMealplanRequest(
                DayOfWeek.MONDAY, MealType.BREAKFAST, "recipe-1");

        MealPlan mealplan1 = service.updateMealplan("client-1", "plan-1",
                request1);

        assertEquals("recipe-1", mealplan1.getSchedule()
                .get(0).breakfast().sourceRecipeId());
        assertEquals(MealType.BREAKFAST, mealplan1.getSchedule()
                .get(0).breakfast().mealType());
        assertEquals(30, mealplan1.getSchedule()
                .get(0).breakfast().totalTimeMinutes());

        // successfully replace lunch recipe in a mealplan
        UpdateMealplanRequest request2 = new UpdateMealplanRequest(
                DayOfWeek.MONDAY, MealType.LUNCH, "recipe-2");

        MealPlan mealplan2 = service.updateMealplan("client-1", "plan-1",
                request2);

        assertEquals("recipe-2", mealplan2.getSchedule()
                .get(0).lunch().sourceRecipeId());
        assertEquals(MealType.LUNCH, mealplan2.getSchedule()
                .get(0).lunch().mealType());
        assertEquals(30, mealplan2.getSchedule().get(0)
                .lunch().totalTimeMinutes());

        // successfully replace dinner recipe in a mealplan
        UpdateMealplanRequest request3 = new UpdateMealplanRequest(
                DayOfWeek.MONDAY, MealType.DINNER, "recipe-3");

        MealPlan mealplan3 = service.updateMealplan("client-1", "plan-1",
                request3);

        assertEquals("recipe-3", mealplan3.getSchedule()
                .get(0).dinner().sourceRecipeId());
        assertEquals(MealType.DINNER, mealplan3.getSchedule()
                .get(0).dinner().mealType());
        assertEquals(30, mealplan3.getSchedule().get(0)
                .dinner().totalTimeMinutes());

        // invalid client id, valid mealplan id, and valid request
        MealPlan mealplan4 = service.updateMealplan("client-2", "plan-1",
                request1);

        assertNull(mealplan4);

        // valid client id, invalid mealplan id, and valid request
        MealPlan mealplan5 = service.updateMealplan("client-1", "plan-2",
                request1);

        assertNull(mealplan5);

        // valid ids and invalid request (blank recipe ID)
        UpdateMealplanRequest request4 = new UpdateMealplanRequest(
                DayOfWeek.MONDAY, MealType.LUNCH, " ");

        assertThrows(IllegalArgumentException.class,
                () -> service.updateMealplan("client-1", "plan-1", request4));

        // valid client id, valid mealplan id, and null request
        assertThrows(IllegalArgumentException.class,
                () -> service.updateMealplan("client-1", "plan-1", null));

        // allergen constraint
        UpdateMealplanRequest request5 = new UpdateMealplanRequest(
                DayOfWeek.MONDAY, MealType.BREAKFAST, "recipe-allergen");
        
        assertThrows(NoSuchElementException.class,
                () -> service.updateMealplan("client-1", "plan-1", request5));

        // diet constraint
        UpdateMealplanRequest request6 = new UpdateMealplanRequest(
                DayOfWeek.MONDAY, MealType.LUNCH, "recipe-diet");
        
        assertThrows(NoSuchElementException.class,
                () -> service.updateMealplan("client-1", "plan-1", request6));

        // max prep time constraint
        UpdateMealplanRequest request7 = new UpdateMealplanRequest(
                DayOfWeek.MONDAY, MealType.DINNER, "recipe-maxtime");

         assertThrows(NoSuchElementException.class,
                () -> service.updateMealplan("client-1", "plan-1", request7));

        // calories constraint
        UpdateMealplanRequest request8 = new UpdateMealplanRequest(
                DayOfWeek.MONDAY, MealType.DINNER, "recipe-calories");
        
        assertThrows(NoSuchElementException.class,
                () -> service.updateMealplan("client-1", "plan-1", request8));

        // changing recipe of non-existent day in mealplan
        UpdateMealplanRequest request9 = new UpdateMealplanRequest(
                DayOfWeek.TUESDAY, MealType.DINNER, "recipe-3");
        
        assertThrows(IllegalArgumentException.class,
                () -> service.updateMealplan("client-1", "plan-1", request9));

        // changing recipe with mismatch meal type
        UpdateMealplanRequest request10 = new UpdateMealplanRequest(
                DayOfWeek.MONDAY, MealType.BREAKFAST, "recipe-2");
        
        assertThrows(IllegalArgumentException.class,
                () -> service.updateMealplan("client-1", "plan-1", request10));
    }

    @Test
    void testSaveRecipeToLibrary() throws Exception {
        // recipe is not in clients library, adds to library
        ClientLibrary lib = service.saveRecipeToLibrary("client-1", "recipe-2");
        assertEquals("client-1", lib.getClientId());
        assertTrue(lib.getCatalogIds().contains("recipe-2"));

        // client-2 has no library yet, library will be created,
        // and the recipe will be added
        ClientLibrary newLib = service.
                saveRecipeToLibrary("client-2", "recipe-1");
        assertEquals("client-2", newLib.getClientId());
        assertEquals(List.of("recipe-1"), newLib.getCatalogIds());

        // recipe is already in library, throws illegal argument
        assertThrows(IllegalArgumentException.class,
            () -> service.saveRecipeToLibrary("client-1", "recipe-1"));

        // recipe id for recipe doesn't exist, throws illegal argument
        assertThrows(IllegalArgumentException.class,
            () -> service.saveRecipeToLibrary("client-1", "invalid-id"));
    }

    @Test
    void testListRecipesInLibrary() throws Exception {
        // client with saved recipe returns matching catalog recipe
        List<CatalogRecipe> recipes = service.listRecipesInLibrary("client-1");
        assertEquals(1, recipes.size());
        assertEquals("recipe-1", recipes.get(0).getId());

        // unknown client returns empty list
        List<CatalogRecipe> unknown = service.listRecipesInLibrary("unknown");
        assertTrue(unknown.isEmpty());
    }
    @Test
    void testListRecipesWithNoLibrary() throws Exception {
        // client with no library returns empty list
        List<CatalogRecipe> noLibrary =
            service.listRecipesInLibrary("client-2");
        assertTrue(noLibrary.isEmpty());
    }
    @Test
    void testListRecipesWithUnknownClient() throws Exception {
        // unknown client returns empty list
        List<CatalogRecipe> unknown = service.listRecipesInLibrary("unknown");
        assertTrue(unknown.isEmpty());
    }

    @Test
    void testRemoveRecipeFromLibrarySuccess() throws Exception {
        // successfully removes a recipe that is in the library
        CatalogRecipe removed =
            service.removeRecipeFromLibrary("client-1", "recipe-1");
        assertEquals("recipe-1", removed.getId());

        // recipe no longer in library after removal
        List<CatalogRecipe> after =
            service.listRecipesInLibrary("client-1");
        assertTrue(after.isEmpty());
    }

    @Test
    void testRemoveRecipeNotInCatalog() {
        // recipe id not in catalog, throws illegal argument
        assertThrows(IllegalArgumentException.class,
            () -> service.removeRecipeFromLibrary("client-1", "invalid-id"));
    }

    @Test
    void testRemoveRecipeNotInLibrary() {
        // recipe exists in catalog but not in client's library
        assertThrows(IllegalArgumentException.class,
            () -> service.removeRecipeFromLibrary("client-1", "recipe-2"));
    }

    @Test
    void testRemoveRecipeClientHasNoLibrary() {
        // client has no library, throws illegal argument
        assertThrows(IllegalArgumentException.class,
            () -> service.removeRecipeFromLibrary("client-2", "recipe-1"));
    }
}
