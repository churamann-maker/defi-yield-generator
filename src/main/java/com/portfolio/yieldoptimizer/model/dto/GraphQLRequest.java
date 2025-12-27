package com.portfolio.yieldoptimizer.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Generic GraphQL request structure for The Graph API.
 *
 * The Graph is a decentralized indexing protocol that allows querying
 * blockchain data via GraphQL. Each protocol (Aave, Uniswap, etc.)
 * has its own "subgraph" that indexes its smart contract events.
 *
 * GraphQL Benefits over REST:
 * - Request exactly the fields you need
 * - Single request for related data
 * - Strong typing and introspection
 *
 * Example query for Aave reserves:
 * {
 *   reserves(where: {symbol_in: ["USDC", "DAI", "USDT"]}) {
 *     symbol
 *     name
 *     liquidityRate
 *     totalATokenSupply
 *     availableLiquidity
 *   }
 * }
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GraphQLRequest {

    /**
     * The GraphQL query string.
     * Can include query, mutation, or subscription operations.
     */
    private String query;

    /**
     * Optional operation name if query contains multiple operations.
     */
    private String operationName;

    /**
     * Variables to substitute into the query.
     * Used for parameterized queries.
     *
     * Example:
     * Query: "query GetReserve($symbol: String!) { reserve(symbol: $symbol) { ... } }"
     * Variables: {"symbol": "USDC"}
     */
    private Map<String, Object> variables;
}
