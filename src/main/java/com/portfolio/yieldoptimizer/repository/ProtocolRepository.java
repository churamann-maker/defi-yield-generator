package com.portfolio.yieldoptimizer.repository;

import com.portfolio.yieldoptimizer.model.entity.Protocol;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.model.enums.ProtocolType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for Protocol entity operations.
 *
 * Protocols are relatively static - they're added when we support new
 * yield sources. The main queries are for filtering by chain/type.
 */
@Repository
public interface ProtocolRepository extends JpaRepository<Protocol, Long> {

    /**
     * Find a protocol by name and chain.
     * Each protocol can exist on multiple chains as separate deployments.
     *
     * @param name  Protocol name (e.g., "Aave V3")
     * @param chain Blockchain network
     * @return The protocol if found
     */
    Optional<Protocol> findByNameAndChain(String name, Chain chain);

    /**
     * Find all protocols on a specific chain.
     * Useful for chain-specific queries.
     *
     * @param chain Blockchain network
     * @return List of protocols on that chain
     */
    List<Protocol> findByChain(Chain chain);

    /**
     * Find all protocols of a specific type.
     * Useful for filtering by protocol category (lending, DEX, etc.).
     *
     * @param type Protocol type
     * @return List of protocols of that type
     */
    List<Protocol> findByType(ProtocolType type);

    /**
     * Find all active protocols.
     * Inactive protocols are excluded from data collection and queries.
     *
     * @return List of active protocols
     */
    List<Protocol> findByActiveTrue();

    /**
     * Find active protocols on a specific chain.
     *
     * @param chain Blockchain network
     * @return List of active protocols on that chain
     */
    List<Protocol> findByChainAndActiveTrue(Chain chain);

    /**
     * Find protocols by name pattern (case-insensitive).
     * Useful for search functionality.
     *
     * @param namePattern Pattern to match (e.g., "aave")
     * @return List of matching protocols
     */
    @Query("SELECT p FROM Protocol p WHERE LOWER(p.name) LIKE LOWER(CONCAT('%', :pattern, '%'))")
    List<Protocol> findByNameContainingIgnoreCase(@Param("pattern") String namePattern);

    /**
     * Check if a protocol exists by name and chain.
     *
     * @param name  Protocol name
     * @param chain Blockchain network
     * @return true if protocol exists
     */
    boolean existsByNameAndChain(String name, Chain chain);

    /**
     * Get protocols sorted by TVL (highest first).
     * TVL is an indicator of protocol trust and liquidity.
     *
     * @return List of protocols sorted by TVL descending
     */
    @Query("SELECT p FROM Protocol p WHERE p.active = true ORDER BY p.totalTvlUsd DESC NULLS LAST")
    List<Protocol> findAllActiveOrderByTvlDesc();
}
