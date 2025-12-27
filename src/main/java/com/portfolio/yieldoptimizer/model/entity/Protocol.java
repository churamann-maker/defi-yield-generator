package com.portfolio.yieldoptimizer.model.entity;

import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.model.enums.ProtocolType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents a DeFi protocol that offers yield opportunities.
 *
 * A protocol is a smart contract system on a blockchain that allows
 * users to earn yield on their crypto assets. Examples:
 * - Aave: Lending protocol where you earn interest from borrowers
 * - Uniswap: DEX where you earn fees from providing liquidity
 * - Yearn: Aggregator that automatically optimizes yield strategies
 *
 * Each protocol can exist on multiple chains. For example, Aave V3
 * is deployed on Ethereum, Arbitrum, Optimism, and more. Each deployment
 * is a separate Protocol entity because gas costs and yields differ.
 */
@Entity
@Table(name = "protocols",
        uniqueConstraints = @UniqueConstraint(columnNames = {"name", "chain"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Protocol {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Protocol name (e.g., "Aave V3", "Compound V3", "Uniswap V3").
     * Combined with chain, forms a unique identifier.
     */
    @Column(nullable = false, length = 100)
    private String name;

    /**
     * Which blockchain this protocol deployment exists on.
     * Different chains have different gas costs and risk profiles.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Chain chain;

    /**
     * Type of protocol (LENDING, DEX, etc.).
     * Determines how yield is generated and associated risks.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ProtocolType type;

    /**
     * Main contract address on the blockchain.
     * This is the entry point for user interactions.
     *
     * For Aave on Arbitrum: 0xa97684ead0e402dC232d5A977953DF7ECBaB3CDb (PoolAddressesProvider)
     * For verification: https://arbiscan.io/address/{contractAddress}
     */
    @Column(name = "contract_address", length = 42)
    private String contractAddress;

    /**
     * Website URL for user reference and verification.
     */
    @Column(length = 255)
    private String website;

    /**
     * Total Value Locked across all pools in this protocol (in USD).
     * Higher TVL generally indicates more trust and liquidity.
     * Updated periodically with yield data.
     */
    @Column(name = "total_tvl_usd")
    private Double totalTvlUsd;

    /**
     * Whether this protocol is actively being tracked.
     * Allows disabling protocols without deleting historical data.
     */
    @Column(nullable = false)
    @Builder.Default
    private Boolean active = true;

    /**
     * When this protocol record was created.
     */
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * When this protocol record was last updated.
     */
    @Column(name = "updated_at")
    private Instant updatedAt;

    /**
     * Yield snapshots associated with this protocol.
     * Lazy loaded to avoid fetching all historical data.
     */
    @OneToMany(mappedBy = "protocol", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<YieldSnapshot> yieldSnapshots = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
        updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    /**
     * Returns a unique identifier string for this protocol.
     * Format: "name-chain" (e.g., "aave-v3-arbitrum")
     */
    public String getUniqueId() {
        return name.toLowerCase().replace(" ", "-") + "-" + chain.getId();
    }
}
