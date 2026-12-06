package com.coms4156.mealplanningservice.service;

import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;
import com.google.cloud.storage.StorageOptions;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * Google Cloud Storage implementation.
 */
@Service
@Profile("!test & !local")
public final class GcsStorageService implements StorageService {

  /** The GCS storage client. */
  private final Storage storage;

  /** The GCS bucket name. */
  private final String bucketName;

  /**
   * Uses application-default credentials in the deployed application.
   *
   * @param bucketName configured bucket containing the shared JSON files
   */
  @Autowired
  public GcsStorageService(
      @Value("${gcs.bucket-name}") final String bucketName) {
    this(StorageOptions.getDefaultInstance().getService(), bucketName);
  }

  /**
   * Accepts a client so tests use the actual SDK without cloud access.
   *
   * @param storage GCS client, including an explicitly local test client
   * @param bucketName bucket containing the shared JSON files
   */
  public GcsStorageService(final Storage storage, final String bucketName) {
    this.storage = Objects.requireNonNull(storage, "storage");
    this.bucketName = Objects.requireNonNull(bucketName, "bucketName");
  }

  /**
   * Initializes seed data in GCS if missing.
   *
   * @throws IOException if an I/O error occurs
   */
  @PostConstruct
  public void initializeData() throws IOException {
    String[] files = {
        "clients.json",
        "food_recipes.json",
        "mealplans.json",
        "libraries.json",
    };
    for (String fileName : files) {
      initializeFile(fileName);
    }
  }

  /**
   * Creates one missing object without overwriting another instance's write.
   *
   * @param fileName bundled seed file to initialize
   * @throws IOException when the seed or storage cannot be read or written
   */
  private void initializeFile(final String fileName) throws IOException {
    BlobId blobId = BlobId.of(bucketName, fileName);
    try {
      if (storage.get(blobId) != null) {
        return;
      }
      try (InputStream input = getClass()
          .getResourceAsStream("/data/" + fileName)) {
        if (input == null) {
          throw new IOException("Missing bundled storage seed");
        }
        BlobInfo info = BlobInfo.newBuilder(blobId)
            .setContentType("application/json").build();
        try {
          storage.create(info, input.readAllBytes(),
              Storage.BlobTargetOption.doesNotExist());
        } catch (StorageException e) {
          if (e.getCode() != 412) {
            throw e;
          }
          // Another instance created the object after the existence check.
        }
      }
    } catch (StorageException e) {
      throw new IOException("Unable to initialize shared storage", e);
    }
  }

  /** {@inheritDoc} */
  @Override
  public String readFile(final String fileName) throws IOException {
    BlobId blobId = BlobId.of(bucketName, fileName);
    try {
      byte[] content = storage.readAllBytes(blobId);
      return new String(content, StandardCharsets.UTF_8);
    } catch (StorageException e) {
      throw new IOException("Unable to read shared storage", e);
    }
  }

  /** {@inheritDoc} */
  @Override
  public void writeFile(final String fileName, final String content)
      throws IOException {
    BlobId blobId = BlobId.of(bucketName, fileName);
    BlobInfo blobInfo = BlobInfo
        .newBuilder(blobId)
        .setContentType("application/json")
        .build();
    try {
      storage.create(blobInfo, content.getBytes(StandardCharsets.UTF_8));
    } catch (StorageException e) {
      throw new IOException("Unable to write shared storage", e);
    }
  }
}
