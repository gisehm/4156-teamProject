# Meal Planning Service

This is the accept_cookies repository for our Meal Planning Service (COMS-4156 Fall 2026)

## Links to group Jira Board

Meal Planning Service Jira - https://accept-cookies.atlassian.net/jira/software/projects/MPS/boards/1?sprintStarted=true&filter=&groupBy=none

## Building and Running a Local Instance

In order to build and use this service you must install the following (This guide assumes Mac but the Maven README has instructions for both Windows and Mac):

1. Maven 3.10.0 (or latest version): https://maven.apache.org/download.cgi Download and follow the installation instructions depending on your system (Windows, Mac, etc).

2. JDK 25: This project used JDK 25 for development so that is what we recommend you use: https://www.oracle.com/java/technologies/downloads/#java25

3. VSCode IDE: I recommend using Visual Studio Code but you are free to use any other IDE that you are comfortable with: https://code.visualstudio.com/download?_exp_download=fb315fc982

4. When you open VSCode you have the option to clone from a GitHub repo; paste the following in your terminal
```git clone https://github.com/gisehm/4156-teamProject.git```.

5. In order to build the project with maven you can run ```mvn spring-boot:run```. You can run the tests either via the test files described below or by running ```mvn test``` from the ```MealPlanningService``` folder.

6. If you wish to run the style checker you can with ```mvn checkstyle:check``` or ```mvn checkstyle:checkstyle``` if you wish to generate the report.

The endpoints are listed below in the "API Endpoints" section, with brief descriptions of their parameters. For in-depth examples and system-level tests of them, see the section "Postman Test Documentation" below.

## Running a Cloud based Instance

Service URL: https://meal-planning-service-441033941199.us-east1.run.app

The application defaults to the `local` profile, which uses local files.
On December 7, 2026, Giselle confirmed the team's bucket is `mps_data` and
reported deploying with `SPRING_PROFILES_ACTIVE=prod` and
`GCS_BUCKET_NAME=mps_data`.

Both `prod` and `cloud` select `GcsStorageService`, whose profile condition is
`!test & !local`. Keep `local`, `test` and `mealplan-demo` out of the active
profiles for this deployment so it uses GCS and the real recipe catalog.

The configured Cloud Run runtime service account must be able to read, create
and replace objects in that bucket. The Google Storage SDK uses application-default
credentials from this runtime identity; `gcloud auth login` authenticates the
deployer and does not grant the running service access to the bucket. At startup,
the GCS adapter initializes missing `clients.json`, `food_recipes.json`,
`mealplans.json` and `libraries.json` from the bundled data and preserves existing
objects.

To deploy with those profile and bucket settings from the repository root:

```bash
gcloud auth login
gcloud config set project meal-planning-service-516517
cd MealPlanningService
gcloud run deploy meal-planning-service --source . --region us-east1 \
  --allow-unauthenticated \
  --update-env-vars="SPRING_PROFILES_ACTIVE=prod,GCS_BUCKET_NAME=mps_data"
```

This example uses `--update-env-vars` to keep other configured environment
variables; the reported deployment command used `--set-env-vars` with the same
profile and bucket values. The Dockerfile
does not set the storage profile or bucket, so these settings belong to the
Cloud Run revision. Public Cloud Run access still requires an application
`X-API-Key` on every endpoint except client registration.

The profile and bucket values above are maintainer-reported deployment settings.
The revision receiving traffic, its environment, runtime service account and
bucket permissions have not been independently inspected for this guide.
See [GCS startup and verification scope](MealPlanningService/docs/mealplan-post-local.md#gcs-startup-and-verification-scope)
for the local ADC setup and SDK test scope, and Google's guides to
[environment variables](https://cloud.google.com/run/docs/configuring/services/environment-variables)
and [service identity](https://cloud.google.com/run/docs/securing/service-identity).

## Clients

Two independent clients are included that talk to the service over its public REST API:

- **FitTrack** — React web app (workout log, food log, calorie summary, meal plans). See [`webapp/README.md`](webapp/README.md).
- **fitmeals CLI** — Python command-line client that maps fitness goals (bulk / cut / maintain) to diet and calorie constraints. See [`client/README.md`](client/README.md).

## Running Tests

The unit tests are located under the directory ```MealPlanningService/src/test/java/com/coms4156/mealplanningservice```.

From there, you can press the 'Run' button next to any ```@Test``` section to see the results.

To see the system-level tests, see the section "Postman Test Documentation" below.

### Integration Tests

`FullFlowIntegrationTests` starts the real server and sends real HTTP requests that run full client flows (register, create, read, update and delete a meal plan, wrong API keys, saving recipes, restart). It uses the real file storage in a temporary folder, so the committed data files are not changed.

From the `MealPlanningService` folder, run:

```
./mvnw test -Dtest=FullFlowIntegrationTests
```

## Postman Test Documentation

When running tests in Postman, point them to: 
http://localhost:8080 /endpoint

Specific Tests confirming proper returning of HTTP status codes and content types are ran during Continuous Integration as well.

The collection is `MealPlanningService/postman/MealPlanningService.postman_collection.json`. It registers two clients, then checks the success, 400, 401, 403, 404 and 409 responses of the client, meal plan and recipe endpoints, with assertions on each status code and, for errors, the message. The requests depend on each other (client A and B, then the plan), so run them in order.

For `POST /v1/clients` and `POST /v1/clients/{client_id}/recipes`, the collection also checks the input partitions and boundaries:
- Names: empty, null, padded with spaces (trimmed), one character, and a duplicate typed in another case.
- 400 errors: malformed JSON, zero limits, a capitalised diet tag and an unsupported allergen.
- 404: an unknown meal type.
- The 4-minute prep time and 160 kcal limits, which match the fastest breakfast exactly, each tried with the value one below.
- A find → save → find flow: once client A saves a recipe, the same search returns a different recipe for A but still returns the saved one to client B.

Recipes in a client's meal plan are also in its library, so `POST /recipes` skips them for that client. That's why the boundary requests run as client B.

The independent `4. POST mealplan boundaries` folder registers its own fresh client.
It checks day/week plans, daily calories and preparation limits, the two-day
no-repeat window, and POST → GET equality. For each numeric limit it tries zero,
negative, decimal, string and overflowing values (400). The valid limits of 1
and the maximum calorie integer are unfillable with the bundled catalog (422);
the maximum preparation integer remains valid (201). A final GET verifies that
rejected POSTs did not modify the earlier week plan. This does not establish that
every object in the storage bucket was unchanged.

Run only this folder against a local or hosted service with:
`newman run MealPlanningService/postman/MealPlanningService.postman_collection.json --folder "4. POST mealplan boundaries" --env-var baseUrl=<service-url>`.
Use the ordinary local/cloud profile and the real catalog. API keys are generated
at runtime; do not export them into the committed collection.

1. Start the service with the `local` profile and a private data folder containing `clients.json`, `mealplans.json` and `libraries.json` (each initially `[]`), plus a copy of the bundled `food_recipes.json`, so the committed seed data is not changed:
   `java -jar target/MealPlanningService-0.0.1-SNAPSHOT.jar --spring.profiles.active=local --storage.local-directory=/absolute/path/to/private-data --server.address=127.0.0.1 --server.port=8080`
2. Import the collection into Postman and run it with the Collection Runner, or from the command line: `newman run MealPlanningService/postman/MealPlanningService.postman_collection.json --env-var baseUrl=http://127.0.0.1:8080`

## Test Types

Every test class in `MealPlanningService/src/test/java` is listed below by type, with what it checks and what it integrates with. All of them run in CI as part of `mvn clean verify`. To run one class, run `./mvnw test -Dtest=<ClassName>` from the `MealPlanningService` folder.

- **Unit tests** check one class, with its collaborators mocked or not needed.
- **Controller tests** call `ApiController` through MockMvc, with `MealPlanningService` mocked.
- **Internal integration tests** run several of our classes together, such as controller, service, nutrition and storage, usually on JSON files in a temporary folder.
- **External integration tests** check how our code uses an outside resource: the file system, Google Cloud Storage or the USDA FoodData Central API. Cloud Storage and USDA are replaced by local stand-in servers, so the tests run offline and need no credentials.

### Unit tests

| Test class | What it checks |
|---|---|
| `ClientRegistrationServiceTests` | `MealPlanningService.registerClient` with storage mocked: generated ID and key, trimmed names, duplicate names in any case (409), empty, blank and one-character names, storage failures. |
| `ApiKeyAuthenticationTests` | `MealPlanningService.authenticate` with storage mocked: valid, unknown, null and blank keys, and storage failures. |
| `FindRecipeServiceTests` | `MealPlanningService.findRecipe` with storage mocked: the valid and invalid partitions of every request field and the values at and next to each boundary (e.g. a 10-minute limit includes a 10-minute recipe, 9 excludes it, 0 is rejected), and picking the quickest matching recipe. |
| `FindRecipeNutritionTests` | `findRecipe` with a fixed nutrient table: `max_calories` at, one below and far below a recipe's calories; `low_fat`, `high_protein` and `low_carb`; ties broken by calories closest to the limit. |
| `NutritionServiceTests` | `NutritionService` with `UsdaClient` mocked: per-serving sums from the saved table, the USDA fallback for missing ingredients (looked up only once), salt from sodium, energy shares and rounding. |
| `RecipeFilterTests` | `AllergenChecker` and `DietChecker`: whole-word allergen matching, the vegetarian and vegan rules, and the energy-share limits for `low_fat`, `high_protein` and `low_carb`. |
| `RecipeModelTests` | The client registration and find-recipe request models, and the catalog recipe model. |
| `FindMealPlanServiceTests` | Finding a saved meal plan with storage mocked: the owner's plan, an unknown ID, another client's plan (not found), null IDs, storage failures. |
| `MealPlanModelTests` | `MealPlan` written to and read back from JSON: every meal, the calories and the constraints survive the round trip. |
| `CreateMealPlanRequestTest` | Parsing the `POST /mealplan` body: `day` and `week`, missing restrictions, the largest allowed integer, duplicate tags, and invalid bodies and values. |
| `MealPlanGeneratorTest` | `MealPlanGenerator` scheduling rules: the daily calorie band, breakfast-lunch-dinner order, tie-breaks, the 3-day no-repeat rule, and the day reported when a plan cannot be filled. |
| `MealPlanPostServiceTest` | `MealPlanPostService` with storage mocked: appending a plan without replacing others, a first plan in an empty file, no writes when a day cannot be filled or a diet is unsatisfiable, invalid stored files, read and write failures. |

### Controller tests

| Test class | What it checks |
|---|---|
| `ClientRegistrationControllerTests` | `POST /v1/clients`: snake_case fields, no API key needed, 201, 400 (missing, empty, null, blank name; malformed JSON) and 409. |
| `FindRecipeControllerTests` | `POST /v1/clients/{client_id}/recipes`: response fields including `nutrients`, 200, 400, 401 (no key, unknown key), 403 and 404. |
| `GetMealPlanControllerTests` | `GET /v1/clients/{client_id}/mealplan/{mealplan_id}`: 200, 401, 403, 404 and storage failures. |

### Internal integration tests

| Test class | What it integrates |
|---|---|
| `FullFlowIntegrationTests` | The whole application on a random port over real HTTP, with `LocalFileStorageService` in a temporary folder: registration, the meal plan create/read/update/delete flow, wrong API keys, saving recipes, and data kept after a restart (see "Integration Tests" above). |
| `FindRecipeLibraryFlowTests` | The whole application over real HTTP with the bundled catalog and file storage: a client finds a recipe, saves it with `POST /recipes/{recipe_id}`, and then gets a different recipe from the same search, or a 404 once every match is saved. |
| `ApiControllerTest` | The Spring application through MockMvc: real `ApiController` and `MealPlanningService` with the test storage (`LocalStorageService`, JSON files in a temporary folder). Covers `DELETE` and `PATCH` meal plan (including constraint violations) and the recipe library endpoints. |
| `MealPlanningServiceUnitTests` | The real `MealPlanningService` in the Spring context with the same test storage: deleting and updating meal plans and the recipe library operations, checked against the JSON files. Despite its name, it runs as an integration test. |
| `MealPlanPostIntegrationTest` | `POST` and `GET /mealplan` through Spring with the demo recipe fixtures and temporary file storage: day and week plans, restrictions, 401/403 before body parsing, no partial save on failure, and plans kept private to their client. |
| `CatalogMealPlanIntegrationTest` | `POST /mealplan` with the real recipe catalog, the saved nutrition table and file storage: a full week round trip with nutrition and cached recipe IDs, and no writes when a day fails. |
| `MealPlanPostProfileTest` | Normal startup exposes `POST /mealplan` backed by the real catalog. |
| `CatalogMealPlanCandidatesTest` | `CatalogMealPlanCandidates` with real `LocalFileStorageService` files: filtering by diet, allergens and time, and saving plan recipes to the right client's library. |
| `MealDetailsTests` | Recipe details on meal plan meals: copied from the catalog, written to JSON, kept when a plan is saved and read back from files, and saved for the new recipe on `PATCH`. |

### External integration tests

| Test class | Outside resource | What it checks |
|---|---|---|
| `LocalFileStorageServiceTest` | File system | Creating and replacing files, readers never seeing half-written JSON, and a failed replacement keeping the old file. |
| `GcsStorageServiceTest` | Google Cloud Storage (Google SDK against a local stand-in) | Creating missing seed files, missing objects and failed reads or writes reported as errors, and safe concurrent setup. |
| `GcsMealPlanIntegrationTest` | Google Cloud Storage, over real HTTP | `POST` and `GET /mealplan` storing and reading the plan through the Google SDK, and what is left behind when the final write fails. |
| `FoodDataCentralClientTests` | USDA FoodData Central API (local stand-in server) | The request sent, reading nutrients from the response, and no call without a key; errors, no matches and invalid JSON return nothing. |
| `FullFlowIntegrationTests` | File system | Also listed above: clients and plans are still there after the application restarts on the same data folder. |

Test helpers (not tests): `TestConfig` and `LocalStorageService` provide the file-based test storage, and `GcsJsonApiFixture` is the local Google Cloud Storage stand-in.

The Postman collection (previous section) tests the endpoints from outside, as a client would, against the running service in CI.

## Changes from the Proposal

The service provides the eight operations from the proposal, plus one extra endpoint for saving a recipe. The differences are listed below. The "API Endpoints" section describes the service as it is now.

**Finding and saving recipes**
* **Finding and saving are two calls.** In the proposal, `POST /v1/clients/{client_id}/recipes` found a recipe and saved it. Now it only returns the recipe, and the new `POST /v1/clients/{client_id}/recipes/{recipe_id}` saves it to the client's library. A client can look at a recipe before keeping it, and repeated find calls still skip recipes already saved.
* **The library stores catalog recipe IDs.** Saved recipes keep their catalog ID instead of getting a new `recipe_id`. `GET /v1/clients/{client_id}/recipes` returns the catalog records (`id`, `name`, `url`, `description`, `course`, `diet`, `total_time`, `ingredients`, `instructions`), not the `POST /recipes` output format.
* **`DELETE /v1/clients/{client_id}/recipes/{recipe_id}` returns 200 with the removed recipe** instead of 204 No Content.

**Recipe data and nutrition**
* **Ingredients are names without amounts, and there is no image.** The recipe dataset lists ingredient names only and has no pictures, so `ingredients` is a list of strings instead of amount/unit/item objects, and responses have no `image` field.
* **Nutrition is estimated from a standard portion per ingredient.** Without amounts, the service cannot scale USDA values per ingredient as proposed. It uses a saved USDA FoodData Central table (see `POST /v1/clients/{client_id}/recipes` below) and calls the FoodData Central API only for ingredients missing from that table.

**Meal plans**
* **The response uses camelCase fields and a list of days.** A plan has `id` (not `mealplan_id`), `clientId`, `timeFrame`, `diet`, `allergens`, `maxCalories`, `maxPrepTimeMins` and `schedule`. `schedule` is a list with one entry per day (`day`, `breakfast`, `lunch`, `dinner`) instead of an object keyed by day name. Each meal has `sourceRecipeId`, `mealType`, `calories`, `totalTimeMinutes`, `name`, `url`, `ingredients` and `nutrients`.
* **The PATCH body uses different names and values.** It is `{"day":"MONDAY","mealtype":"DINNER","recipeId":"..."}` instead of `day`, `meal_type` and `new_recipe_id` with lowercase values.
* **PATCH accepts any catalog recipe.** The new recipe does not have to be in the client's library.
* **PATCH only checks the upper calorie limit.** The day's new total must be at most `max_calories`. The 80% lower bound applies only when a plan is generated.
* **Some PATCH errors return 400.** A day that is not in the plan, or a recipe of the wrong meal type, returns 400. A recipe that breaks the plan's allergen, diet, prep-time, calorie or no-repeat rules returns 422 with the broken rule named.

**Errors, storage and tools**
* **An unknown `client_id` returns 403, not 404.** The API key must belong to the client in the path, so a request for any other client ID, existing or not, returns 403.
* **Storage is JSON files or Google Cloud Storage, not PostgreSQL.** The service saves clients, libraries and meal plans as JSON files in a local folder when run locally, and in a Cloud Storage bucket on Cloud Run. Tests use temporary folders and a local Cloud Storage stand-in instead of an H2 database.
* **Project management uses Jira, not Trello.** The board link is at the top of this README.

## API Endpoints

All endpoints are under `/v1`. Every endpoint except `POST /v1/clients` needs an `X-API-Key` header holding the API key of a registered client. A client can only reach its own data: its key must match the `client_id` in the URL. Errors are returned as JSON in the form `{"error": "<message>"}`.

Each endpoint below lists its inputs, outputs, side effects, status codes, and any required call order.

### POST /v1/clients

Registers a new client. This is the only endpoint that does not need an `X-API-Key` header.

**Inputs**

| Where | Name | Description |
| --- | --- | --- |
| Body | `name` | The client's name. Required, must not be blank, and is trimmed |

**Output (201)**: the new client as JSON.

| Field | Description |
| --- | --- |
| `client_id` | The generated client ID, used in the path of the other endpoints |
| `name` | The client's name |
| `api_key` | The generated API key, sent as `X-API-Key` to the other endpoints |

**Side effects**: the new client is added to `clients.json`.

**Status codes**

| Code | When |
| --- | --- |
| 201 | The client was registered |
| 400 | The body is missing, or `name` is missing or blank |
| 409 | The name is already registered (compared ignoring case and surrounding spaces) |
| 500 | The clients file could not be read or written |

**Call order**: none. Call this first, since every other endpoint needs the returned `client_id` and `api_key`.

**Example scenario**

1. Start the service: `mvn spring-boot:run` from the `MealPlanningService` folder (it listens on `http://127.0.0.1:8080`).
2. Register a client:

```
curl -X POST http://127.0.0.1:8080/v1/clients \
  -H "Content-Type: application/json" -d '{"name":"Dana"}'
```

Response (`201`):

```
{"client_id":"8a42cd6d-d235-40de-a9cf-9eeb4f001cbe","name":"Dana","api_key":"397da63b-3b42-444e-b552-cb8715365c9e"}
```

**Ways it should not work** (each returns an error and changes nothing):

| Request | Result | Why |
| --- | --- | --- |
| No body, or `{"name":"  "}` | 400 `{"error":"name is required and must not be blank"}` | There is no name to register |
| `{"name":"alice"}` when `Alice` exists | 409 `{"error":"Client name already registered: alice"}` | Names must be unique |

### POST /v1/clients/{client_id}/recipes

Finds the catalog recipe that best matches the client's constraints: of all recipes that pass every constraint, the one with the shortest total time. Ties go to the recipe whose calories are closest to `max_calories`, then to the lowest recipe ID. Recipes already in the client's recipe library are skipped, so after the client saves a recipe, the same request returns the next best one.

**Nutrition is an estimate.** The recipe catalog lists ingredient names without amounts or servings, so calories cannot be exact. Each ingredient contributes a standard per-serving portion (for example 1 g for salt and ground spices, 10 g for oils, 50 g for rice or flour, 75 g for vegetables) with its USDA FoodData Central values per 100 g. The values come from `MealPlanningService/src/main/resources/data/ingredient_nutrients.json`, built from the USDA SR Legacy dataset by `MealPlanningService/scripts/build_ingredient_nutrients.py`, which explains how to rebuild it. Ingredients missing from that file are looked up through the FoodData Central API when a `USDA_API_KEY` environment variable is set (free key: https://api.data.gov/signup); without a key they are skipped.

**Inputs**

| Where | Name | Description |
| --- | --- | --- |
| Header | `X-API-Key` | The API key of the client in the path |
| Path | `client_id` | The ID of the client making the request |
| Body | `meal_type` | Required. The course to match, ignoring case (e.g. `breakfast`, `lunch`, `dinner`, `snack`) |
| Body | `max_prep_time_mins` | Optional. The longest total time in minutes |
| Body | `diet_type` | Optional list from `vegetarian`, `vegan`, `high_protein` (at least 25% of calories from protein), `low_fat` (at most 30% from fat), `low_carb` (at most 25% from carbohydrate) |
| Body | `allergens` | Optional list from `peanuts`, `tree_nuts`, `dairy`, `eggs`, `soy`, `wheat`, `fish`, `shellfish`, `sesame` |
| Body | `max_calories` | Optional. The most estimated calories for one serving |

**Output (200)**: the recipe as JSON, with `recipe_id`, `meal_type`, `name`, `description`, `url`, `ingredients` (list), `total_time_mins` and `nutrients`: the estimated `kcal`, `fat_g`, `saturated_fat_g`, `carbs_g`, `sugars_g`, `fiber_g`, `protein_g` and `salt_g` for one serving. Salt is calculated from USDA's sodium value (salt = sodium × 2.5); a value USDA does not report for an ingredient counts as 0.

**Side effects**: none. Finding a recipe does not save it: to add it to the client's library, call `POST /v1/clients/{client_id}/recipes/{recipe_id}` with the returned `recipe_id`. (The proposal describes finding and saving as one call; the service splits them into these two calls.)

**Status codes**

| Code | When |
| --- | --- |
| 200 | A recipe matches the constraints |
| 400 | The body or `meal_type` is missing, a number is not positive, or a diet or allergen tag is not supported |
| 401 | The `X-API-Key` header is missing or is not a registered key |
| 403 | The key is valid but belongs to a different client than `client_id` in the path |
| 404 | No recipe matches all of the constraints, or every match is already in the client's library |
| 500 | A storage file could not be read |

**Call order**: register the client first (`POST /v1/clients` returns its `client_id` and `api_key`). To get a different recipe for the same constraints, save the returned one with `POST /v1/clients/{client_id}/recipes/{recipe_id}` and call this endpoint again.

**Example scenario**

1. Start the service as above.
2. Ask for a vegan, peanut-free breakfast that takes at most 30 minutes:

```
curl -X POST http://127.0.0.1:8080/v1/clients/b649544e-c51d-4e89-8f3b-cc83f37e8c49/recipes \
  -H "X-API-Key: 540ba996-2ae9-4f72-8b4f-014b463bc4d7" -H "Content-Type: application/json" \
  -d '{"meal_type":"breakfast","max_prep_time_mins":30,"diet_type":["vegan"],"allergens":["peanuts"]}'
```

Response (`200`, description shortened):

```
{"recipe_id":"13EEA8BB8-2860","meal_type":"breakfast","url":"https://www.archanaskitchen.com/the-green-flush-healthy-fresh-juice-recipe","name":"Spiced Bottle Gourd And Spinach Juice Recipe","description":"The Green Flush, is a healthy green juice ...","ingredients":["Bottle gourd (lauki)","Spinach Leaves (Palak)","Cucumber","Ginger","Cumin seeds","Black Salt","Lemon","Water"],"total_time_mins":10,"nutrients":{"kcal":48,"fat_g":0.7,"saturated_fat_g":0.1,"carbs_g":9.8,"sugars_g":1.8,"fiber_g":2.7,"protein_g":3.4,"salt_g":1.1}}
```

**Ways it should not work** (each returns an error and changes nothing):

| Request | Result | Why |
| --- | --- | --- |
| No `X-API-Key` header, or an unknown key | 401 `{"error":"a valid X-API-Key header is required"}` | The service cannot tell who is asking |
| A valid key from client B on client A's URL | 403 `{"error":"this API key cannot access that client"}` | A client may only act for itself |
| `{}` | 400 `{"error":"meal_type is required"}` | The meal type is required |
| `{"meal_type":"lunch","diet_type":["keto"]}` | 400 `{"error":"unsupported diet_type: keto"}` | Only the listed tags are supported (they are case-sensitive) |
| `{"meal_type":"brunch"}` | 404 `{"error":"no recipe matches the constraints"}` | No catalog recipe has that meal type |

### POST /v1/clients/{client_id}/recipes/{recipe_id}

Saves a recipe to the client's library. The `recipe_id` comes from the `recipe_id` field returned by `POST /v1/clients/{client_id}/recipes`.

**Inputs**

| Where | Name | Description |
| --- | --- | --- |
| Header | `X-API-Key` | The API key of the client in the path |
| Path | `client_id` | The ID of the client whose library to update |
| Path | `recipe_id` | The ID of the recipe to save |

**Output (200)**: the client's updated library as JSON, with `clientId` and `catalogIds` (a list of saved recipe IDs including the one just added).

**Side effects**: the recipe ID is added to the client's entry in `libraries.json`. If the client has no library entry yet, one is created.

**Status codes**

| Code | When |
| --- | --- |
| 200 | The recipe was saved |
| 401 | The `X-API-Key` header is missing or is not a registered key |
| 403 | The key is valid but belongs to a different client than `client_id` in the path |
| 404 | The `recipe_id` is not in the catalog |
| 409 | The recipe is already in the client's library |
| 500 | A storage file could not be read or written |

**Call order**: register the client first, then find a recipe with `POST /v1/clients/{client_id}/recipes` to get a valid `recipe_id`.

**Ways it should not work** (each returns an error and changes nothing):

| Request | Result | Why |
| --- | --- | --- |
| No `X-API-Key` header, or an unknown key | 401 `{"error":"a valid X-API-Key header is required"}` | The service cannot tell who is asking |
| A valid key from client B on client A's URL | 403 `{"error":"this API key cannot access that client"}` | A client may only modify its own library |
| A `recipe_id` not in the catalog | 404 `{"error":"The recipe that was requested was not found."}` | There is nothing to save |
| A `recipe_id` already in the library | 409 `{"error":"The recipe is already added to the list."}` | Duplicates are not allowed |

### GET /v1/clients/{client_id}/recipes

Returns all recipes saved in the client's library.

**Inputs**

| Where | Name | Description |
| --- | --- | --- |
| Header | `X-API-Key` | The API key of the client in the path |
| Path | `client_id` | The ID of the client whose library to list |

**Output (200)**: a JSON array of catalog recipes. Each element has `id`, `name`, `url`, `description`, `course`, `diet`, `total_time`, `ingredients` (a `|`-separated string of ingredient names), and `instructions`. Returns an empty array `[]` if the library has no saved recipes.

**Side effects**: none. This is a read-only call.

**Status codes**

| Code | When |
| --- | --- |
| 200 | The request is authorised (even if the library is empty) |
| 401 | The `X-API-Key` header is missing or is not a registered key |
| 403 | The key is valid but belongs to a different client than `client_id` in the path |
| 500 | A storage file could not be read |

**Call order**: register the client first. Save recipes with `POST /v1/clients/{client_id}/recipes/{recipe_id}`.

**Ways it should not work** (each returns an error and changes nothing):

| Request | Result | Why |
| --- | --- | --- |
| No `X-API-Key` header, or an unknown key | 401 `{"error":"a valid X-API-Key header is required"}` | The service cannot tell who is asking |
| A valid key from client B on client A's URL | 403 `{"error":"this API key cannot access that client"}` | A client may only list its own library |

### DELETE /v1/clients/{client_id}/recipes/{recipe_id}

Removes a recipe from the client's library. Returns the removed recipe.

**Inputs**

| Where | Name | Description |
| --- | --- | --- |
| Header | `X-API-Key` | The API key of the client in the path |
| Path | `client_id` | The ID of the client whose library to update |
| Path | `recipe_id` | The ID of the recipe to remove |

**Output (200)**: the removed catalog recipe as JSON, with `id`, `name`, `url`, `description`, `course`, `diet`, `total_time`, `ingredients` (a `|`-separated string of ingredient names), and `instructions`.

**Side effects**: the recipe ID is removed from the client's entry in `libraries.json`.

**Status codes**

| Code | When |
| --- | --- |
| 200 | The recipe was removed from the library |
| 401 | The `X-API-Key` header is missing or is not a registered key |
| 403 | The key is valid but belongs to a different client than `client_id` in the path |
| 404 | The recipe ID is not in the catalog, or it is not in the client's library |
| 500 | A storage file could not be read or written |

**Call order**: the recipe must have been saved first with `POST /v1/clients/{client_id}/recipes/{recipe_id}`.

**Ways it should not work** (each returns an error and changes nothing):

| Request | Result | Why |
| --- | --- | --- |
| No `X-API-Key` header, or an unknown key | 401 `{"error":"a valid X-API-Key header is required"}` | The service cannot tell who is asking |
| A valid key from client B on client A's URL | 403 `{"error":"this API key cannot access that client"}` | A client may only modify its own library |
| A `recipe_id` not in the catalog | 404 `{"error":"The recipe was not found."}` | Nothing to remove |
| A `recipe_id` in the catalog but not in the client's library | 404 `{"error":"The client library does not have this recipe in it."}` | Recipe was never saved |

### POST /v1/clients/{client_id}/mealplan

POST creates a day or week from the real recipe catalog and the shared
standard-portion nutrition estimates. It uses local files under `local`,
or the configured GCS bucket under `prod` or `cloud`. The request uses
`time_frame`, `max_calories`, `diet_type`, `allergens`, and
`max_prep_time_mins`; the response uses the shared model's camelCase fields.
After generating the full schedule, it caches selected catalog IDs in the
client's `libraries.json` entry and appends the shared `MealPlan` to
`mealplans.json`. The returned `id` can be passed directly to GET below.
Every selected recipe must satisfy all requested diet tags. If the catalog
cannot produce a feasible schedule, POST returns 422 with `failed_day`;
valid request fields alone do not guarantee a plan.
Explicit `local,mealplan-demo` still selects the synthetic fixture provider.
See [POST setup, contract, and limitations](MealPlanningService/docs/mealplan-post-local.md),
including estimated nutrition, 422 behavior and the JSON storage limits.

### GET /v1/clients/{client_id}/mealplan/{mealplan_id}

Retrieves one saved meal plan.

**Inputs**

| Where | Name | Description |
| --- | --- | --- |
| Header | `X-API-Key` | The API key of the client that owns the plan |
| Path | `client_id` | The ID of the client that owns the plan |
| Path | `mealplan_id` | The ID of the meal plan to retrieve |

**Output (200)**: the stored meal plan as JSON.

| Field | Description |
| --- | --- |
| `id` | The meal plan ID |
| `clientId` | The ID of the client that owns the plan |
| `timeFrame` | `day` or `week` |
| `diet` | The diets the plan was built for (list) |
| `allergens` | The allergens the plan avoids (list) |
| `maxCalories` | The most calories allowed per day, or `null` if there was no limit |
| `maxPrepTimeMins` | The longest preparation time in minutes, or `null` if there was no limit |
| `schedule` | A list of days. Each has `day` and the three meals `breakfast`, `lunch` and `dinner` |

Each meal (`breakfast`, `lunch`, `dinner`) has these fields:

| Field | Description |
| --- | --- |
| `sourceRecipeId` | The catalog recipe ID |
| `mealType` | `BREAKFAST`, `LUNCH` or `DINNER` |
| `calories` | The estimated calories of one serving |
| `totalTimeMinutes` | The total time to make the recipe, in minutes |
| `name` | The recipe name |
| `url` | The link to the original recipe |
| `ingredients` | The ingredient names (list) |
| `nutrients` | The estimated nutrition of one serving: `kcal`, `fat_g`, `saturated_fat_g`, `carbs_g`, `sugars_g`, `fiber_g`, `protein_g` and `salt_g` |

`name`, `url`, `ingredients` and `nutrients` are saved when POST creates the plan or PATCH replaces a meal. Plans made with the synthetic `mealplan-demo` recipes, or saved before these fields were added, leave them out. Nutrition is estimated because the catalog has no ingredient amounts (see POST /v1/clients/{client_id}/recipes).

**Side effects**: none. This is a read-only call.

**Status codes**

| Code | When |
| --- | --- |
| 200 | The plan exists and belongs to the client |
| 401 | The `X-API-Key` header is missing or is not a registered key |
| 403 | The key is valid but belongs to a different client than `client_id` in the path |
| 404 | The client has no meal plan with that ID. Another client's plan also returns 404, so plan IDs cannot be probed |
| 500 | A storage file could not be read |

**Call order**: register the client first (`POST /v1/clients` returns its `client_id` and `api_key`). POST then creates the plan in the shared `mealplans.json` array, locally or in GCS.

**Example scenario**

1. Start the service: `mvn spring-boot:run` from the `MealPlanningService` folder (it listens on `http://127.0.0.1:8080`).
2. Create a plan with `POST /v1/clients/{client_id}/mealplan` (or add one owned by a registered client to `mealplans.json`, for example one with `"id": "demo-plan-1"`).
3. Request it with that client's ID and API key:

```
curl http://127.0.0.1:8080/v1/clients/b649544e-c51d-4e89-8f3b-cc83f37e8c49/mealplan/demo-plan-1 \
  -H "X-API-Key: 540ba996-2ae9-4f72-8b4f-014b463bc4d7"
```

Response (`200`):

```
{"id":"demo-plan-1","clientId":"b649544e-c51d-4e89-8f3b-cc83f37e8c49","timeFrame":"day","diet":[],"allergens":[],"maxCalories":1800,"maxPrepTimeMins":40,
 "schedule":[{"day":"MONDAY",
  "breakfast":{"sourceRecipeId":"161339C42-6383","mealType":"BREAKFAST","calories":160,"totalTimeMinutes":4,
   "name":"Fried Egg Recipe - Sunny Side Up","url":"https://www.archanaskitchen.com/fried-egg-recipe-sunny-side-up",
   "ingredients":["Whole Egg","Sunflower Oil","Salt and Pepper"],
   "nutrients":{"kcal":160,"fat_g":14.8,"saturated_fat_g":2.6,"carbs_g":0.4,"sugars_g":0.2,"fiber_g":0.0,"protein_g":6.3,"salt_g":1.1}},
  "lunch":{...},
  "dinner":{...}}]}
```

`lunch` and `dinner` have the same fields as `breakfast` (shortened here).

**Ways it should not work** (each returns an error and changes nothing):

| Request | Result | Why |
| --- | --- | --- |
| No `X-API-Key` header | 401 `{"error":"a valid X-API-Key header is required"}` | The service cannot tell who is asking |
| An unknown API key | 401 (same body) | The key does not belong to any registered client |
| A valid key from client B on client A's URL | 403 `{"error":"this API key cannot access that client"}` | A client may only read its own data |
| Client B's key and client B's ID, but client A's plan ID | 404 `{"error":"meal plan not found"}` | The plan is not B's, and the service does not reveal that it exists |
| A plan ID that does not exist | 404 `{"error":"meal plan not found"}` | There is nothing to return |

### DELETE /v1/clients/{client_id}/mealplan/{mealplan_id}
* Expected Input Parameters: apiKey ("X-API-Key" final String in the request header), clientId (final String in path variable), mealplanId (final String in path variable)
* Expected Output: HTTP 204 No Content status code
* Deletes a client's mealplan by ID.
* Upon Success: HTTP 204 Status Code is returned.
* Upon Failure: 
    * HTTP 401 Status Code is returned if the API Key does not exist or is invalid.
    * HTTP 403 Status Code is returned if the client ID does not exist or is invalid.
    * HTTP 404 Status Code is returned if the mealplan ID does not exist or is invalid.

### PATCH /v1/clients/{client_id}/mealplan/{mealplan_id}
* Expected Input Parameters: apiKey ("X-API-Key" final String in the request header), clientId (final String in path variable), mealplanId (final String in path variable), request (final UpdateMealplanRequest in request body)
    - Request body includes `day` user wants to update, `mealtype` they want to target (BREAKFAST, LUNCH, or DINNER), and `recipeId` they want to update the mealplan with.
        - Example: {"day":"MONDAY", "mealtype":"BREAKFAST", "recipeId":"recipe-1"} means user wants to replace current recipe for Monday Breakfast to recipe-1.
* Expected Output: HTTP 200 OK status code
* Updates a client's mealplan by changing a recipe.
* Upon Success: HTTP 200 Status Code is returned.
* Upon Failure: 
    * HTTP 400 Status Code is returned if the request is invalid.
    * HTTP 401 Status Code is returned if the API Key does not exist or is invalid.
    * HTTP 403 Status Code is returned if the client ID does not exist or is invalid.
    * HTTP 404 Status Code is returned if the mealplan ID does not exist or is invalid.
    * HTTP 422 Status Code is returned if update violates any mealplan constraints.

## Style Checking Report

We used the tool "checkstyle" to check the style of our code and generate style checking reports. Here is the report as of 12/07/2026: 70 files checked with 0 warnings and 0 errors. ![Project Screenshot](reports/checkstylereport.png)

## Branch Coverage Reporting

We used JaCoCo to perform branch analysis in order to see the branch coverage of the relevant code within the code base. See below for the report as of 12/07/2026: 91% branch coverage (432 of 473 branches) and 97% instruction coverage. CI fails the build if branch coverage drops below 80%. ![Project Screenshot](reports/jacocoreport.png)

## Bug Testing
Utilized PMD for MacOS to squash bugs (https://pmd.github.io/). 

Within the `MealPlanningService` folder run this in terminal: `pmd check -d src -R rulesets/java/quickstart.xml -f text`

## Static Code Analysis

We used PMD to perform static analysis on our codebase, see below for the report as of 12/07/2026: PMD 7.28.0 with the quickstart ruleset found no problems. ![Project Screenshot](reports/pmdreport.png)

## Meal-plan generator review

The meal-selection algorithm remains independent of HTTP and storage. See the
[algorithm scope and verification](MealPlanningService/docs/mealplan-generator.md).
With JDK 25 selected, run `sh mvnw clean verify` from `MealPlanningService`.

## Continuous Integration Report

This repository using GitHub Actions to perform continous integration, to view the latest results go to the following link: https://github.com/gisehm/4156-teamProject/actions/workflows/ci.yml

Click on the latest job on the top under "X workflow runs" then Click 'build' under jobs finally click the drop down next to all the action items to read the logs made during their execution

## AI Usage

### Nooraan Faizah
Did not use AI in creating most of the features and main code files. Used AI (Claude Code with Claude Sonnet 5.5 and Claude Opus 5.5) only to write a few unit tests and part of README documentation. Used AI to assist with the Postman collection for the first iteration demo. Example prompts (simplfified):

* "Write a Postman collection that tests our client, meal plan and recipe endpoints, including the success and error cases."
* "Fix the Checkstyle errors in my test files (missing Javadoc comments on fields)."
  
Token usage (Claude Sonnet 5.5 and Claude Opus 5.5): about 75K output tokens and 13M input tokens, mostly cached context re-read on each turn.

### Yerzhan Abeyev
Did not use AI in creating most of the features and main code files. Used AI (Claude Opus 5.5) only to help write a few unit tests and part of the README documentation. In iteration 2 also used it to:
* write additional partition and boundary test cases for my endpoints;
* help add the rule that `POST /recipes` skips recipes already saved in the client's library;
* add Postman requests that check the new behavior and the input boundaries.

Example prompts (simplified):
* "Fix the Checkstyle errors in my test files (missing Javadoc comments on fields, a line longer than 80 characters)."
* "Add unit tests for the uncovered branches in my client registration and find-recipe code (null or blank names, a missing request body, vegan and vegetarian diet edge cases, empty ingredient lists)."
* "Document POST /v1/clients and POST /v1/clients/{client_id}/recipes in the README: inputs, output, side effects, status codes, call order and an example scenario."
* "Write a Python script that maps each recipe ingredient to a USDA FoodData Central food and a standard portion, and saves the nutrition values to a JSON file the service can read."
* "Review the following assignment requirements and tell me what still needs to be done in my part to satisfy them in the README."
* "Write a few additional test cases for valid and invalid equivalence partitions and boundary values of POST /v1/clients and POST /v1/clients/{client_id}/recipes."
* "Help me make POST /v1/clients/{client_id}/recipes skip recipes the client has already saved to its library, without changing the save endpoint."
* "Add Postman requests that check the new skip behavior and the boundaries of my endpoints, and run them with Newman like CI does."

Also used AI to write the Python script that copies the ingredient nutrition data from the USDA FoodData Central dataset (`MealPlanningService/scripts/build_ingredient_nutrients.py`).

Token usage (Claude Opus 5.5): about 380K output tokens and 150M input tokens, mostly cached context re-read on each turn.

### Ashton Damond Lollis
Did not use AI in creating the core service features: `GET /v1/clients/{client_id}/recipes` (list saved recipes), `POST /v1/clients/{client_id}/recipes/{recipe_id}` (save recipe to library), and `DELETE /v1/clients/{client_id}/recipes/{recipe_id}` (remove recipe from library). Used AI (Claude Code with Claude Sonnet 4.6) to verify that the unit tests written for those endpoints were correct, and to build the FitTrack React web client and its supporting tooling. Example prompts (simplified):

* "Are these unit tests for my list, save, and remove recipe library endpoints correct?"

* "Build a React + Vite webapp that uses the Meal Planning Service as a backend — workout log, food log, calorie summary, history, and meal plans tabs."
* "Add a username and password login system where the frontend stores the client_id and api_key invisibly and the user only sees a username and password."
* "Show ingredients and instructions on recipe cards, handling both the array format from find-recipe and the pipe-separated string format from the library endpoint."
* "Add Log and Info buttons to each meal slot in the meal plan view, persisting plans to localStorage so they survive tab switches."
* "Add date navigation to the food log so users can browse past days."
* "Add an aggregate stats bar to the workout history tab (total sessions, kcal burned, volume lifted)."
* "Write a full Playwright E2E test suite covering registration, login, workout log, food log, and meal plans."
* "Fix the failing Playwright tests — strict mode violations from ambiguous locators and missing label/id associations on form fields."
* "Write a README for the webapp client explaining how to run it, connect it to the cloud service, and run the E2E tests."

Token usage (Claude Sonnet 4.6): approximately 200K output tokens and 50M input tokens, mostly cached context re-read on each turn.

### Giselle Muriel
Did not use AI in creation of code, tests, or README documentation.

### Yuwen Gong

Did not use AI in creation of code, tests, or README documentation.

## Third-Party Code & Data
* Food Recipes used for food_recipes.json: https://www.kaggle.com/datasets/sarthak71/food-recipes
* Ingredient nutrition used for ingredient_nutrients.json: USDA FoodData Central, SR Legacy dataset (April 2018), https://fdc.nal.usda.gov
* Maven Wrapper (`MealPlanningService/mvnw`, `mvnw.cmd` and `.mvn/wrapper/`), version 3.3.4, from the Apache Maven project under the Apache License 2.0: https://maven.apache.org/tools/wrapper/. It downloads Maven 3.10.0 so the project builds without a local Maven install.

## Tools Used

This section includes notes on tools and technologies used in building this project, as well as any additional details if applicable.

* GitHub Actions CI
    * This is enabled via the "Actions" tab on GitHub.
    * Runs on every push and pull request to `main`. It runs `mvn clean verify`, which checks style with Checkstyle, runs all JUnit tests, fails if JaCoCo branch coverage is below 80%, and fails on PMD violations. It then generates the Checkstyle report, starts the service on fresh data files, and runs the Postman collection with Newman.
* Build and dependency manager: Maven
    * Handles Spring Boot dependencies and plugins (JaCoCo, Checkstyle, PMD) in one pom.xml.
* Mocking framework: Mockito
    * To test our recipe-selection and meal-plan logic, we’ll mock that client and return fixed nutrient values.
* Checkstyle
    * We use Checkstyle for code reporting.
* PMD
    * We are using PMD to do static analysis of our Java code.
* JUnit
    * JUnit tests get run automatically as part of the CI pipeline.
* JaCoCo
    * We use JaCoCo for generating code coverage reports.
* Postman
    * We used Postman for testing that the APIs work.
* IDE: VS Code
    * Runs Maven, JUnit, and Checkstyle
* Project management: Jira
    * Board with a card per endpoint and per task, so how the work is split across teammates is visible.
