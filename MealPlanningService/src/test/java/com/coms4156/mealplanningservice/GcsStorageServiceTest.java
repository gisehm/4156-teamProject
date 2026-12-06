package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.coms4156.mealplanningservice.service.GcsStorageService;
import com.google.cloud.storage.StorageException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Exercises the production adapter through real SDK HTTP calls on loopback. */
@Timeout(30)
class GcsStorageServiceTest {

  /** Bucket name that exists only inside each test fixture. */
  private static final String BUCKET = "local-test-bucket";

  @Test
  void initializesMissingSeedsIncludingLibrariesAndPreservesExistingObjects()
      throws Exception {
    try (GcsJsonApiFixture fixture = new GcsJsonApiFixture()) {
      String existing = "[{\"id\":\"already-registered\"}]";
      fixture.putObject(BUCKET, "clients.json", existing);
      GcsStorageService storage =
          new GcsStorageService(fixture.client(), BUCKET);

      storage.initializeData();
      storage.initializeData();

      assertEquals(existing, fixture.object(BUCKET, "clients.json"));
      assertEquals(0, fixture.writes(BUCKET, "clients.json"));
      for (String file : List.of(
          "food_recipes.json", "mealplans.json", "libraries.json")) {
        assertEquals(seed(file), fixture.object(BUCKET, file));
        assertEquals(1, fixture.writes(BUCKET, file));
      }
    }
  }

  @Test
  void readsAndReplacesUtf8ContentWithEncodedObjectNames() throws Exception {
    try (GcsJsonApiFixture fixture = new GcsJsonApiFixture()) {
      GcsStorageService storage =
          new GcsStorageService(fixture.client(), BUCKET);
      String name = "nested/计划 + meal?#%.json";
      String first = "[{\"name\":\"午餐 café\"}]\n";

      storage.writeFile(name, first);
      assertEquals(first, storage.readFile(name));
      assertEquals(first, fixture.object(BUCKET, name));

      storage.writeFile(name, "[]");
      assertEquals("[]", storage.readFile(name));
      assertEquals(2, fixture.writes(BUCKET, name));
    }
  }

  @Test
  void missingObjectsBecomeIoExceptions() throws Exception {
    try (GcsJsonApiFixture fixture = new GcsJsonApiFixture()) {
      GcsStorageService storage =
          new GcsStorageService(fixture.client(), BUCKET);

      IOException failure = assertThrows(IOException.class,
          () -> storage.readFile("missing.json"));

      assertEquals(404, assertInstanceOf(
          StorageException.class, failure.getCause()).getCode());
    }
  }

  @ParameterizedTest
  @ValueSource(ints = {403, 503})
  void readAndWriteFailuresPropagateAsIoExceptions(final int status)
      throws Exception {
    try (GcsJsonApiFixture fixture = new GcsJsonApiFixture()) {
      GcsStorageService storage =
          new GcsStorageService(fixture.client(), BUCKET);
      fixture.failRequests(status);

      IOException read = assertThrows(IOException.class,
          () -> storage.readFile("mealplans.json"));
      IOException write = assertThrows(IOException.class,
          () -> storage.writeFile("mealplans.json", "[]"));

      assertEquals(status, assertInstanceOf(
          StorageException.class, read.getCause()).getCode());
      assertEquals(status, assertInstanceOf(
          StorageException.class, write.getCause()).getCode());
      assertEquals(0, fixture.writes(BUCKET, "mealplans.json"));
    }
  }

  @Test
  void initializationDoesNotSwallowMetadataFailures() throws Exception {
    try (GcsJsonApiFixture fixture = new GcsJsonApiFixture()) {
      GcsStorageService storage =
          new GcsStorageService(fixture.client(), BUCKET);
      fixture.failRequests(403);

      IOException failure = assertThrows(IOException.class,
          storage::initializeData);

      assertEquals(403, assertInstanceOf(
          StorageException.class, failure.getCause()).getCode());
    }
  }

  @Test
  void initializationDoesNotSwallowUploadFailures() throws Exception {
    try (GcsJsonApiFixture fixture = new GcsJsonApiFixture()) {
      GcsStorageService storage =
          new GcsStorageService(fixture.client(), BUCKET);
      fixture.failWrites(503);

      IOException failure = assertThrows(IOException.class,
          storage::initializeData);

      assertEquals(503, assertInstanceOf(
          StorageException.class, failure.getCause()).getCode());
      assertEquals(0, fixture.writes(BUCKET, "clients.json"));
    }
  }

  @Test
  void concurrentInitializationCannotReplaceAnObjectCreatedAfterTheLookup()
      throws Exception {
    try (GcsJsonApiFixture fixture = new GcsJsonApiFixture()) {
      String existing = "[{\"id\":\"newly-registered\"}]";
      fixture.putObject(BUCKET, "clients.json", existing);
      fixture.hideNextMetadataRead(BUCKET, "clients.json");
      GcsStorageService storage =
          new GcsStorageService(fixture.client(), BUCKET);

      storage.initializeData();

      assertEquals(existing, fixture.object(BUCKET, "clients.json"));
      assertEquals(0, fixture.writes(BUCKET, "clients.json"));
      assertNotNull(fixture.object(BUCKET, "libraries.json"));
    }
  }

  /**
   * Reads the exact bundled seed instead of mirroring its schema in the test.
   *
   * @param name bundled seed filename
   * @return complete UTF-8 seed content
   * @throws IOException if the bundled seed cannot be read
   */
  private String seed(final String name) throws IOException {
    try (InputStream input = getClass().getResourceAsStream("/data/" + name)) {
      assertNotNull(input);
      return new String(input.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
