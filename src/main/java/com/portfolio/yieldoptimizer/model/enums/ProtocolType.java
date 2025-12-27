package com.portfolio.yieldoptimizer.model.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Types of DeFi protocols that generate yield.
 *
 * Each protocol type has different risk/reward characteristics
 * and mechanics for generating returns.
 */
@Getter
@RequiredArgsConstructor
public enum ProtocolType {

    /**
     * LENDING: Protocols like Aave, Compound.
     *
     * How it works:
     * - You deposit assets into a lending pool
     * - Borrowers take loans from the pool, paying interest
     * - Your yield comes from interest paid by borrowers
     *
     * Risks:
     * - Smart contract bugs
     * - Bad debt if liquidations fail
     * - Variable rates can drop suddenly
     *
     * Typical APY: 1-10% for stablecoins
     */
    LENDING("Lending Protocol - Earn interest from borrowers"),

    /**
     * DEX: Decentralized exchanges like Uniswap, Curve.
     *
     * How it works:
     * - You provide liquidity to trading pairs
     * - Traders pay fees when swapping
     * - Your yield comes from trading fees
     *
     * Risks:
     * - Impermanent loss (IL) when prices diverge
     * - Smart contract bugs
     * - Low volume = low fees
     *
     * Typical APY: 2-20% depending on volume and IL
     */
    DEX("DEX - Earn trading fees from liquidity provision"),

    /**
     * YIELD_AGGREGATOR: Protocols like Yearn, Beefy.
     *
     * How it works:
     * - You deposit into a vault
     * - Protocol automatically farms best yields
     * - Compounds rewards for you
     *
     * Risks:
     * - Additional smart contract layer
     * - Strategy risks
     * - Performance fees (usually 10-20%)
     *
     * Typical APY: Varies widely, aims to beat underlying
     */
    YIELD_AGGREGATOR("Yield Aggregator - Automated yield optimization"),

    /**
     * LIQUID_STAKING: Protocols like Lido, Rocket Pool.
     *
     * How it works:
     * - You stake ETH (or other PoS tokens)
     * - Receive liquid staking token (stETH, rETH)
     * - Earn staking rewards while keeping liquidity
     *
     * Risks:
     * - Slashing risk from validators
     * - Smart contract bugs
     * - De-peg risk of liquid token
     *
     * Typical APY: 3-5% for ETH staking
     */
    LIQUID_STAKING("Liquid Staking - Stake while maintaining liquidity"),

    /**
     * STABLECOIN: Protocols like MakerDAO, Frax.
     *
     * How it works:
     * - Various mechanisms (collateralized, algorithmic)
     * - Yield from stability fees or other sources
     *
     * Risks:
     * - De-peg risk
     * - Collateral volatility
     * - Governance risks
     *
     * Typical APY: 1-5% for savings products
     */
    STABLECOIN("Stablecoin Protocol - Yield from stability mechanisms");

    /**
     * Human-readable description of the protocol type.
     */
    private final String description;
}
