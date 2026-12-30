package com.papermarkets.market;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/** Read side of the markets table. All writes go through {@link MarketWriter}. */
@Entity
@Immutable
@Table(name = "markets")
public class Market {

  @Id private Long id;

  @Enumerated(EnumType.STRING)
  private MarketSource source;

  private String externalId;
  private String eventTitle;
  private String title;

  @Column(columnDefinition = "text")
  private String description;

  @Enumerated(EnumType.STRING)
  private Category category;

  @Enumerated(EnumType.STRING)
  private Sport sport;

  private String yesLabel;
  private String noLabel;
  private String imageUrl;

  private String logoUrl;

  private String otherLogoUrl;
  private String sourceUrl;
  private String yesToken;
  private String seriesTicker;

  @Enumerated(EnumType.STRING)
  private MarketStatus status;

  private BigDecimal yesBid;
  private BigDecimal yesAsk;
  private BigDecimal lastPrice;

  @Column(name = "volume_24h")
  private BigDecimal volume24h;

  private BigDecimal volumeTotal;
  private Instant openedAt;
  private Instant closesAt;
  private BigDecimal yesPayout;
  private Instant resolvedAt;
  private Instant createdAt;
  private Instant syncedAt;

  protected Market() {}

  public MarketRef ref() {
    return new MarketRef(externalId, yesToken, seriesTicker);
  }

  public boolean isOpen() {
    return status == MarketStatus.OPEN;
  }

  public Long getId() {
    return id;
  }

  public MarketSource getSource() {
    return source;
  }

  public String getExternalId() {
    return externalId;
  }

  public String getEventTitle() {
    return eventTitle;
  }

  public String getTitle() {
    return title;
  }

  public String getDescription() {
    return description;
  }

  public Category getCategory() {
    return category;
  }

  public Sport getSport() {
    return sport;
  }

  public String getYesLabel() {
    return yesLabel;
  }

  public String getNoLabel() {
    return noLabel;
  }

  public String getImageUrl() {
    return imageUrl;
  }

  public String getLogoUrl() {
    return logoUrl;
  }

  public String getOtherLogoUrl() {
    return otherLogoUrl;
  }

  public String getSourceUrl() {
    return sourceUrl;
  }

  public MarketStatus getStatus() {
    return status;
  }

  public BigDecimal getYesBid() {
    return yesBid;
  }

  public BigDecimal getYesAsk() {
    return yesAsk;
  }

  public BigDecimal getLastPrice() {
    return lastPrice;
  }

  public BigDecimal getVolume24h() {
    return volume24h;
  }

  public BigDecimal getVolumeTotal() {
    return volumeTotal;
  }

  public Instant getOpenedAt() {
    return openedAt;
  }

  public Instant getClosesAt() {
    return closesAt;
  }

  public BigDecimal getYesPayout() {
    return yesPayout;
  }

  public Instant getResolvedAt() {
    return resolvedAt;
  }

  public Instant getSyncedAt() {
    return syncedAt;
  }
}
