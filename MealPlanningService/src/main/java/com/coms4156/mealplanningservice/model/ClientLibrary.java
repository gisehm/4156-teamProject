package com.coms4156.mealplanningservice.model;

import java.util.List;

/** Represents a client's saved recipe library. */
public final class ClientLibrary {

  /** The client ID. */
  private String clientId;

  /** The saved recipe IDs. */
  private List<String> catalogIds;

  /** Default constructor. */
  public ClientLibrary() {
    // This constructor is intentionally empty.
  }

  /**
   * Constructs a client library.
   *
   * @param clientId  the client ID
   * @param catalogIds the saved recipe IDs
   */
  public ClientLibrary(final String clientId, final List<String> catalogIds) {
    this.clientId = clientId;
    this.catalogIds = catalogIds;
  }

  /**
   * Gets the client ID.
   *
   * @return the client ID
   */
  public String getClientId() {
    return clientId;
  }

  /**
   * Sets the client ID.
   *
   * @param clientId the client ID
   */
  public void setClientId(final String clientId) {
    this.clientId = clientId;
  }

  /**
   * Gets the saved recipe IDs.
   *
   * @return the saved recipe IDs
   */
  public List<String> getCatalogIds() {
    return catalogIds;
  }

  /**
   * Sets the saved recipe IDs.
   *
   * @param catalogIds the saved recipe IDs
   */
  public void setCatalogIds(final List<String> catalogIds) {
    this.catalogIds = catalogIds;
  }
}
