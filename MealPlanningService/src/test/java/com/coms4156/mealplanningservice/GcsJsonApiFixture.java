package com.coms4156.mealplanningservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.cloud.NoCredentials;
import com.google.cloud.ServiceOptions;
import com.google.cloud.http.HttpTransportOptions;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Local JSON API fixture for real GCS SDK requests; never contacts Google.
 *
 * This implements only object metadata, media reads and byte-array uploads.
 * It does not simulate IAM, durability or all Cloud Storage API behavior.
 */
public final class GcsJsonApiFixture implements AutoCloseable {

  /** JSON serializer for the API metadata and error responses. */
  private final ObjectMapper mapper = new ObjectMapper();

  /** Complete stored object bodies, isolated from all production files. */
  private final Map<String, byte[]> objects = new ConcurrentHashMap<>();

  /** Counts successful SDK uploads without counting fixture setup. */
  private final Map<String, AtomicInteger> uploads = new ConcurrentHashMap<>();

  /** Makes a one-time metadata miss to exercise create-if-absent races. */
  private final Set<String> hiddenMetadata = ConcurrentHashMap.newKeySet();

  /** Loopback-only HTTP server on an automatically selected port. */
  private final HttpServer server;

  /** Optional HTTP failure applied to every request. */
  private volatile int failureStatus;

  /** Optional HTTP failure applied only to uploads. */
  private volatile int uploadFailureStatus;

  /** Optional upload failures selected by exact object name. */
  private final Map<String, Integer> objectUploadFailures =
      new ConcurrentHashMap<>();

  /**
   * Starts the isolated server without credentials or cloud configuration.
   *
   * @throws IOException if the local port cannot be opened
   */
  public GcsJsonApiFixture() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", this::handle);
    server.start();
  }

  /**
   * Constructs the real SDK with bounded timeouts and no retries or auth.
   *
   * @return SDK client that can access only this local endpoint
   */
  public Storage client() {
    return StorageOptions.newBuilder().setProjectId("local-integration")
        .setHost(host()).setCredentials(NoCredentials.getInstance())
        .setRetrySettings(ServiceOptions.getNoRetrySettings())
        .setTransportOptions(HttpTransportOptions.newBuilder()
            .setConnectTimeout(2000).setReadTimeout(2000).build())
        .build().getService();
  }

  /**
   * Supplies a host for tests that build their own SDK client.
   *
   * @return loopback URL including the dynamically allocated port
   */
  public String host() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  /**
   * Seeds an object without recording an SDK upload.
   *
   * @param bucket target bucket name
   * @param name exact object name
   * @param content complete UTF-8 object content
   */
  public void putObject(final String bucket, final String name,
      final String content) {
    objects.put(key(bucket, name), content.getBytes(StandardCharsets.UTF_8));
  }

  /**
   * Reads stored state independently of the SDK under test.
   *
   * @param bucket target bucket name
   * @param name exact object name
   * @return complete UTF-8 content, or null for a missing object
   */
  public String object(final String bucket, final String name) {
    byte[] content = objects.get(key(bucket, name));
    return content == null ? null : new String(content, StandardCharsets.UTF_8);
  }

  /**
   * Counts actual successful SDK uploads.
   *
   * @param bucket target bucket name
   * @param name exact object name
   * @return successful upload count
   */
  public int writes(final String bucket, final String name) {
    AtomicInteger count = uploads.get(key(bucket, name));
    return count == null ? 0 : count.get();
  }

  /**
   * Forces deterministic SDK error responses without contacting Google.
   *
   * @param status HTTP error status
   */
  public void failRequests(final int status) {
    failureStatus = status;
  }

  /**
   * Makes metadata reads work but rejects subsequent writes.
   *
   * @param status HTTP error status
   */
  public void failWrites(final int status) {
    uploadFailureStatus = status;
  }

  /**
   * Rejects uploads to one object while allowing other writes to succeed.
   *
   * @param name exact decoded object name, regardless of bucket
   * @param status HTTP error status
   */
  public void failWritesTo(final String name, final int status) {
    objectUploadFailures.put(name, status);
  }

  /** Restores successful request handling. */
  public void resumeRequests() {
    failureStatus = 0;
    uploadFailureStatus = 0;
    objectUploadFailures.clear();
  }

  /**
   * Simulates another initializer creating an object after a metadata miss.
   *
   * @param bucket target bucket name
   * @param name exact object name
   */
  public void hideNextMetadataRead(final String bucket, final String name) {
    hiddenMetadata.add(key(bucket, name));
  }

  /** Stops the fixture's server and releases its port. */
  @Override
  public void close() {
    server.stop(0);
  }

  /**
   * Handles SDK JSON API requests and always closes the exchange.
   *
   * @param exchange incoming local HTTP request
   * @throws IOException if the request or response cannot be processed
   */
  private void handle(final HttpExchange exchange) throws IOException {
    try {
      if (failureStatus != 0) {
        error(exchange, failureStatus);
      } else {
        dispatch(exchange);
      }
    } finally {
      exchange.close();
    }
  }

  /**
   * Extracts the bucket and routes the supported object operations.
   *
   * @param exchange incoming local HTTP request
   * @throws IOException if a response or upload is invalid
   */
  private void dispatch(final HttpExchange exchange) throws IOException {
    String path = exchange.getRequestURI().getRawPath();
    int start = path.indexOf("/b/");
    int end = path.indexOf("/o", start + 3);
    if (start < 0 || end < 0) {
      error(exchange, 404);
      return;
    }
    String bucket = decodePath(path.substring(start + 3, end));
    if ("GET".equals(exchange.getRequestMethod())
        && path.length() > end + 3) {
      read(exchange, bucket, decodePath(path.substring(end + 3)));
    } else if ("POST".equals(exchange.getRequestMethod())) {
      upload(exchange, bucket);
    } else {
      error(exchange, 400);
    }
  }

  /**
   * Returns raw bytes for media reads or object metadata otherwise.
   *
   * @param exchange incoming local HTTP request
   * @param bucket target bucket name
   * @param name decoded object name
   * @throws IOException if a response cannot be sent
   */
  private void read(final HttpExchange exchange, final String bucket,
      final String name) throws IOException {
    String objectKey = key(bucket, name);
    byte[] content = objects.get(objectKey);
    boolean media = "media".equals(query(exchange).get("alt"));
    if (content == null || (!media && hiddenMetadata.remove(objectKey))) {
      error(exchange, 404);
    } else if (media) {
      respond(exchange, 200, content);
    } else {
      respond(exchange, 200, metadata(bucket, name, content.length));
    }
  }

  /**
   * Accepts the SDK's multipart upload and enforces create-if-absent.
   *
   * @param exchange incoming local HTTP request
   * @param bucket target bucket name
   * @throws IOException if the multipart body cannot be decoded
   */
  private void upload(final HttpExchange exchange, final String bucket)
      throws IOException {
    if (uploadFailureStatus != 0) {
      error(exchange, uploadFailureStatus);
      return;
    }
    Upload upload = decodeUpload(exchange);
    Integer objectFailure = objectUploadFailures.get(upload.name());
    if (objectFailure != null) {
      error(exchange, objectFailure);
      return;
    }
    String objectKey = key(bucket, upload.name());
    if ("0".equals(query(exchange).get("ifGenerationMatch"))
        && objects.containsKey(objectKey)) {
      error(exchange, 412);
      return;
    }
    objects.put(objectKey, upload.content());
    uploads.computeIfAbsent(objectKey, ignored -> new AtomicInteger())
        .incrementAndGet();
    respond(exchange, 200,
        metadata(bucket, upload.name(), upload.content().length));
  }

  /**
   * Describes an upload after the HTTP multipart framing is removed.
   *
   * @param name exact object name from the JSON metadata
   * @param content original bytes from the media part
   */
  private record Upload(String name, byte[] content) { }

  /**
   * Decodes compressed or plain SDK byte-array uploads.
   *
   * @param exchange incoming local upload
   * @return object name and complete object content
   * @throws IOException if upload framing is unsupported or malformed
   */
  private Upload decodeUpload(final HttpExchange exchange) throws IOException {
    byte[] bytes;
    boolean gzip = "gzip".equalsIgnoreCase(
        exchange.getRequestHeaders().getFirst("Content-Encoding"));
    try (InputStream input = gzip
        ? new GZIPInputStream(exchange.getRequestBody())
        : exchange.getRequestBody()) {
      bytes = input.readAllBytes();
    }
    String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
    if (contentType == null || !contentType.contains("boundary=")) {
      String name = query(exchange).get("name");
      if (name == null) {
        throw new IOException("Missing local upload object name");
      }
      return new Upload(name, bytes);
    }
    String boundary = contentType.substring(
        contentType.indexOf("boundary=") + "boundary=".length()).trim();
    if (boundary.startsWith("\"") && boundary.endsWith("\"")) {
      boundary = boundary.substring(1, boundary.length() - 1);
    }
    String[] parts = new String(bytes, StandardCharsets.ISO_8859_1)
        .split(Pattern.quote("--" + boundary));
    if (parts.length < 3) {
      throw new IOException("Invalid local multipart upload");
    }
    JsonNode info = mapper.readTree(partBody(parts[1]));
    return new Upload(info.path("name").asText(), partBody(parts[2]));
  }

  /**
   * Removes only multipart headers and the framing's final CRLF.
   *
   * @param part multipart section preserving original byte values
   * @return section body bytes
   * @throws IOException if the required header boundary is missing
   */
  private static byte[] partBody(final String part) throws IOException {
    int start = part.indexOf("\r\n\r\n");
    if (start < 0 || !part.endsWith("\r\n")) {
      throw new IOException("Invalid local multipart section");
    }
    return part.substring(start + 4, part.length() - 2)
        .getBytes(StandardCharsets.ISO_8859_1);
  }

  /**
   * Creates the minimal object metadata understood by the actual SDK.
   *
   * @param bucket target bucket name
   * @param name exact object name
   * @param size object byte length
   * @return serialized GCS object metadata
   * @throws IOException if metadata serialization fails
   */
  private byte[] metadata(final String bucket, final String name,
      final int size) throws IOException {
    return mapper.writeValueAsBytes(Map.of(
        "kind", "storage#object", "bucket", bucket, "name", name,
        "id", bucket + "/" + name, "size", Integer.toString(size),
        "generation", "1", "metageneration", "1",
        "contentType", "application/json"));
  }

  /**
   * Produces a structured Cloud Storage API error.
   *
   * @param exchange request receiving the error
   * @param status HTTP failure status
   * @throws IOException if a response cannot be sent
   */
  private void error(final HttpExchange exchange, final int status)
      throws IOException {
    respond(exchange, status, mapper.writeValueAsBytes(Map.of(
        "error", Map.of("code", status, "message", "Local storage failure"))));
  }

  /**
   * Sends the complete response body.
   *
   * @param exchange request receiving the response
   * @param status HTTP response status
   * @param body serialized response content
   * @throws IOException if the response cannot be sent
   */
  private static void respond(final HttpExchange exchange, final int status,
      final byte[] body) throws IOException {
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, body.length);
    try (var output = exchange.getResponseBody()) {
      output.write(body);
    }
  }

  /**
   * Parses query parameters using normal HTTP form escaping.
   *
   * @param exchange request whose query is parsed
   * @return decoded query parameter values
   */
  private static Map<String, String> query(final HttpExchange exchange) {
    Map<String, String> values = new HashMap<>();
    String raw = exchange.getRequestURI().getRawQuery();
    if (raw != null) {
      for (String entry : raw.split("&")) {
        String[] pair = entry.split("=", 2);
        values.put(URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
            pair.length == 1 ? ""
                : URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
      }
    }
    return values;
  }

  /**
   * Decodes object paths while preserving literal plus characters.
   *
   * @param value escaped path component
   * @return original object path
   */
  private static String decodePath(final String value) {
    return URLDecoder.decode(value.replace("+", "%2B"),
        StandardCharsets.UTF_8);
  }

  /**
   * Separates bucket and object identities in the fixture's maps.
   *
   * @param bucket bucket name
   * @param name object name
   * @return unambiguous internal map key
   */
  private static String key(final String bucket, final String name) {
    return bucket + "\n" + name;
  }
}
