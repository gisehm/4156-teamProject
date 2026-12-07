package com.coms4156.mealplanningservice;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.http.MediaType;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Import(TestConfig.class)
class ApiControllerTest {

        /**
         * Real Spring web context containing both DELETE and
         * PATCH controllers.
         */
        @Autowired
        private WebApplicationContext context;

        /** Local storage implementation supplied by the test configuration. */
        @Autowired
        private LocalStorageService localStorageService;

        /** Request dispatcher backed by the real Spring web context. */
        private MockMvc mockMvc;

        /** Isolated storage location recreated for every test. */
        @TempDir
        private Path tempDir;

        /** Valid API Key to be used in tests. */
        protected static final String VALID_KEY = "valid-key";

        @BeforeEach
        void setUp() throws Exception {
                mockMvc = MockMvcBuilders.webAppContextSetup(context).build();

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
                        "[{\"clientId\":\"client-1\","
                        + "\"catalogIds\":[\"recipe-1\"]}]");

                localStorageService.setDirectory(tempDir);
        }

        @Test
        void testDeleteMealplan() throws Exception {
                // valid ids & api key, successful delete
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                        "client-1", "plan-1")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isNoContent());

                // valid ids & missing api key, fails
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                        "client-1", "plan-1")
                                .header("X-API-Key", ""))
                                .andExpect(status().isUnauthorized());

                // valid ids & invalid api key, fails
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                        "client-1", "plan-1")
                                .header("X-API-Key", "invalid-key"))
                                .andExpect(status().isUnauthorized());

                // valid api key & invalid mealplan id, fails
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                        "client-1", "plan-2")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isNotFound());

                // valid api key & invalid client id, fails
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                        "client-3", "plan-1")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isForbidden());

                // valid api key & forbidden client id, fails
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                        "client-2", "plan-1")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isForbidden());
        }

        @Test
       void testUpdateMealplan() throws Exception {

               // valid ids + request & api key, successful breakfast update
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-1", "plan-1")
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{\"day\":\"MONDAY\","
                               + "\"mealtype\":\"BREAKFAST\","
                               + "\"recipeId\":\"recipe-1\"}")
                               .header("X-API-Key", "valid-key"))
                               .andExpect(status().isOk());

               // valid ids + request & api key, successful lunch update
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-1", "plan-1")
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{\"day\":\"MONDAY\","
                               + "\"mealtype\":\"LUNCH\","
                               + "\"recipeId\":\"recipe-2\"}")
                               .header("X-API-Key", "valid-key"))
                               .andExpect(status().isOk());

               // valid ids + request & api key, successful dinner update
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-1", "plan-1")
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{\"day\":\"MONDAY\","
                               + "\"mealtype\":\"DINNER\","
                               + "\"recipeId\":\"recipe-3\"}")
                               .header("X-API-Key", "valid-key"))
                               .andExpect(status().isOk());

               // valid ids + request & missing api key, fails
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-1", "plan-1")
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{\"day\":\"MONDAY\","
                               + "\"mealtype\":\"BREAKFAST\","
                               + "\"recipeId\":\"recipe-1\"}")
                               .header("X-API-Key", ""))
                               .andExpect(status().isUnauthorized());

               // valid ids + request & invalid api key, fails
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-1", "plan-1")
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{\"day\":\"MONDAY\","
                               + "\"mealtype\":\"BREAKFAST\","
                               + "\"recipeId\":\"recipe-1\"}")
                               .header("X-API-Key", "invalid-key"))
                               .andExpect(status().isUnauthorized());

               // valid api key & invalid mealplan id, fails
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-1", "plan-2")
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{\"day\":\"MONDAY\","
                               + "\"mealtype\":\"BREAKFAST\","
                               + "\"recipeId\":\"recipe-1\"}")
                               .header("X-API-Key", "valid-key"))
                               .andExpect(status().isNotFound());

               // valid api key & invalid client id, fails
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-3", "plan-1")
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{\"day\":\"MONDAY\","
                               + "\"mealtype\":\"BREAKFAST\","
                               + "\"recipeId\":\"recipe-1\"}")
                               .header("X-API-Key", "valid-key"))
                               .andExpect(status().isForbidden());

               // valid api key & forbidden client id, fails
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-2", "plan-1")
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{\"day\":\"MONDAY\","
                               + "\"mealtype\":\"BREAKFAST\","
                               + "\"recipeId\":\"recipe-1\"}")
                               .header("X-API-Key", "valid-key"))
                               .andExpect(status().isForbidden());

               // valid inputs & invalid request (blank recipe id)
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-1", "plan-1")
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{\"day\":\"MONDAY\","
                               + "\"mealtype\":\"BREAKFAST\","
                               + "\"recipeId\":\"\"}")
                               .header("X-API-Key", "valid-key"))
                               .andExpect(status().isBadRequest());

               // valid inputs & null request, fails
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-1", "plan-1")
                               .contentType(MediaType.APPLICATION_JSON)
                               .header("X-API-Key", "valid-key"))
                               .andExpect(status().isBadRequest());

               // changing recipe of non-existent day in mealplan
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-1", "plan-1")
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{\"day\":\"TUESDAY\","
                               + "\"mealtype\":\"DINNER\","
                               + "\"recipeId\":\"recipe-3\"}")
                               .header("X-API-Key", "valid-key"))
                               .andExpect(status().isBadRequest());

               // changing recipe with mismatch meal type
               mockMvc.perform(patch(
                       "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                       "client-1", "plan-1")
                               .contentType(MediaType.APPLICATION_JSON)
                               .content("{\"day\":\"MONDAY\","
                               + "\"mealtype\":\"BREAKFAST\","
                               + "\"recipeId\":\"recipe-2\"}")
                               .header("X-API-Key", "valid-key"))
                               .andExpect(status().isBadRequest());
       }

       @Test 
       void testUpdateMealplanConstraints() throws Exception {
                // allergen constraint
                mockMvc.perform(patch(
                        "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                        "client-1", "plan-1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"day\":\"MONDAY\","
                                + "\"mealtype\":\"BREAKFAST\","
                                + "\"recipeId\":\"recipe-allergen\"}")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isUnprocessableContent());

                // diet constraint
                mockMvc.perform(patch(
                        "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                        "client-1", "plan-1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"day\":\"MONDAY\","
                                + "\"mealtype\":\"LUNCH\","
                                + "\"recipeId\":\"recipe-diet\"}")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isUnprocessableContent());

                // max prep time constraint
                mockMvc.perform(patch(
                        "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                        "client-1", "plan-1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"day\":\"MONDAY\","
                                + "\"mealtype\":\"DINNER\","
                                + "\"recipeId\":\"recipe-maxtime\"}")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isUnprocessableContent());
                
                // calories constraint
                mockMvc.perform(patch(
                        "/v1/clients/{client_id}/mealplan/{mealplan_id}",
                        "client-1", "plan-1")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"day\":\"MONDAY\","
                                + "\"mealtype\":\"DINNER\","
                                + "\"recipeId\":\"recipe-calories\"}")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isUnprocessableContent());
       }

        @Test
        void testSaveRecipeToLibrary() throws Exception {
                // valid key + recipe not yet in library, adds recipe
                mockMvc.perform(post(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-1", "recipe-2")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isOk());

                // missing API key, authentication failure
                mockMvc.perform(post(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-1", "recipe-2")
                                .header("X-API-Key", ""))
                                .andExpect(status().isUnauthorized());

                // invalid API key, authentication failure
                mockMvc.perform(post(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-1", "recipe-2")
                                .header("X-API-Key", "invalid-key"))
                                .andExpect(status().isUnauthorized());

                // key belongs to a different client, authorization error
                mockMvc.perform(post(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-2", "recipe-2")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isForbidden());

                // recipe ID not in catalog, Not Found failure
                mockMvc.perform(post(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-1", "invalid-id")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isNotFound());

                // recipe already in library, Invalid State Error
                mockMvc.perform(post(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-1", "recipe-1")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isConflict());
        }

        @Test
        void testListRecipesFromClientLibrary() throws Exception {
                // valid key, lists saved recipes
                mockMvc.perform(get(
                        "/v1/clients/{client_id}/recipes", "client-1")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].id")
                                        .value("recipe-1"));

                // missing API key, authentication failure
                mockMvc.perform(get(
                        "/v1/clients/{client_id}/recipes", "client-1")
                                .header("X-API-Key", ""))
                                .andExpect(status().isUnauthorized());

                // invalid API key, authentication failure
                mockMvc.perform(get(
                        "/v1/clients/{client_id}/recipes", "client-1")
                                .header("X-API-Key", "invalid-key"))
                                .andExpect(status().isUnauthorized());

                // key belongs to a different client, authorization error
                mockMvc.perform(get(
                        "/v1/clients/{client_id}/recipes", "client-2")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isForbidden());
        }

        @Test
        void testRemoveRecipeFromClientLibrary() throws Exception {
                // valid key + recipe in library, removed from library
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-1", "recipe-1")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id")
                                        .value("recipe-1"));

                // missing API key, authentication failure
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-1", "recipe-1")
                                .header("X-API-Key", ""))
                                .andExpect(status().isUnauthorized());

                // invalid API key, authentication failure
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-1", "recipe-1")
                                .header("X-API-Key", "invalid-key"))
                                .andExpect(status().isUnauthorized());

                // key belongs to a different client, authorization error
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-2", "recipe-1")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isForbidden());

                // recipe not in library, Not Found
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-1", "recipe-2")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isNotFound());

                // recipe not in catalog, Not Found
                mockMvc.perform(delete(
                        "/v1/clients/{client_id}/recipes/{recipe_id}",
                        "client-1", "invalid-id")
                                .header("X-API-Key", "valid-key"))
                                .andExpect(status().isNotFound());
        }
}
