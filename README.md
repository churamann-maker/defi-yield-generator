# DeFi Yield Optimizer Dashboard

A Spring Boot application that helps small portfolio holders ($2,000) find real yield opportunities in DeFi after accounting for gas costs.

## Why This Matters

**The Problem:** DeFi protocols advertise attractive APYs, but they don't account for blockchain gas costs. For small portfolios, gas costs can eat most or all of your yield.

**Example - $2,000 at 5% APY over 30 days:**

| Chain | Gas Cost | Expected Yield | Real Yield | Real APY | Breakeven |
|-------|----------|----------------|------------|----------|-----------|
| Arbitrum | $0.50 | $8.22 | $7.72 | 4.70% | 3.6 days |
| Ethereum | $50.00 | $8.22 | -$41.78 | -25.4% | 182 days |

**This is why Layer 2s like Arbitrum are essential for small portfolios!**

## Features

- **Real APY Calculations**: Calculate actual returns after gas costs
- **Multi-Protocol Support**: Fetch yield data from Aave (more coming)
- **Optimization Engine**: Find the best opportunities for your portfolio size
- **Risk Filtering**: Filter by LOW/MEDIUM/HIGH risk tolerance
- **Historical Data**: Track yield trends over time
- **Gas Cost Comparison**: Compare costs across chains

## Quick Start

### Prerequisites

- Java 17+
- Maven 3.8+

### Run the Application

```bash
cd defi-yield-optimizer
mvn spring-boot:run
```

The application starts on http://localhost:8080

### Run Tests

```bash
mvn test
```

## API Endpoints

### Get Current Yields

```bash
GET /api/yields/current?chain=arbitrum&token=USDC&amount=2000&timeHorizon=30
```

Returns current yield opportunities with real APY calculations.

**Response:**
```json
[
  {
    "protocolName": "Aave V3",
    "chain": "ARBITRUM",
    "token": "USDC",
    "nominalApy": 4.52,
    "realApy": 4.38,
    "gasCostUsd": 0.54,
    "expectedYieldUsd": 7.41,
    "realYieldUsd": 6.87,
    "breakevenDays": 3.65,
    "riskLevel": "LOW"
  }
]
```

### Optimize Allocation

```bash
GET /api/yields/optimize?amount=2000&timeHorizon=30&riskTolerance=LOW
```

Returns optimized allocation suggestions.

**Response:**
```json
{
  "summary": {
    "totalAmount": 2000.00,
    "timeHorizonDays": 30,
    "riskTolerance": "LOW"
  },
  "allocations": [
    {
      "rank": 1,
      "opportunity": { ... },
      "allocationPercent": 100,
      "allocationAmount": 2000.00,
      "rationale": "Highest real APY (4.38%) after gas costs"
    }
  ],
  "portfolioMetrics": {
    "weightedRealApy": 4.38,
    "totalGasCost": 0.54,
    "numberOfPositions": 1
  }
}
```

### Calculate Specific Scenario

```bash
POST /api/yields/calculate
Content-Type: application/json

{
  "nominalApy": 5.0,
  "depositAmount": 2000,
  "timeHorizonDays": 30,
  "chain": "arbitrum",
  "includeApprovalCost": true
}
```

**Response:**
```json
{
  "nominalApy": 5.0,
  "depositAmount": 2000,
  "timeHorizonDays": 30,
  "totalGasCostUsd": 0.54,
  "expectedYieldUsd": 8.22,
  "realYieldUsd": 7.68,
  "realApy": 4.67,
  "breakevenDays": 3.65,
  "profitableForTimeHorizon": true,
  "recommendation": "Good opportunity! You'd earn $7.68 (4.67% real APY) over 30 days."
}
```

### Compare Gas Costs

```bash
GET /api/gas/compare
```

**Response:**
```json
{
  "arbitrum": {
    "roundTripCostUsd": 0.54,
    "gasPriceGwei": 0.1
  },
  "ethereum": {
    "roundTripCostUsd": 54.00,
    "gasPriceGwei": 30.0
  },
  "insight": "Ethereum is approximately 100x more expensive than Arbitrum for gas"
}
```

### Health Check

```bash
GET /api/health
GET /api/health/details
```

## Key Concepts

### Gas Costs Explained

Every blockchain transaction requires "gas" - payment for computational resources:

```
Gas Cost (USD) = Gas Units × Gas Price (Gwei) × 10^-9 × ETH Price (USD)
```

**Gas Units by Operation:**
| Operation | Gas Units | Arbitrum Cost | Ethereum Cost |
|-----------|-----------|---------------|---------------|
| Approve | 50,000 | $0.015 | $4.50 |
| Deposit | 200,000 | $0.06 | $18.00 |
| Withdraw | 200,000 | $0.06 | $18.00 |
| **Round Trip** | **450,000** | **$0.14** | **$40.50** |

### Real APY Formula

```
Expected Yield = Principal × (APY / 100) × (Days / 365)
Real Yield = Expected Yield - Gas Costs
Real APY = (Real Yield / Principal) × (365 / Days) × 100
Breakeven Days = Gas Costs / (Principal × APY / 100 / 365)
```

### Risk Tolerance Levels

| Level | Tokens | Protocols | Description |
|-------|--------|-----------|-------------|
| LOW | USDC, DAI, USDT | Aave, Compound | Stablecoins only, minimal volatility |
| MEDIUM | + ETH, WBTC | + Uniswap | Major tokens, moderate volatility |
| HIGH | All tokens | All protocols | Higher risk, potentially higher returns |

## Project Structure

```
src/main/java/com/portfolio/yieldoptimizer/
├── YieldOptimizerApplication.java
├── config/
│   ├── WebClientConfig.java      # HTTP client for APIs
│   ├── BlockchainConfig.java     # Chain settings & gas
│   ├── SchedulingConfig.java     # Task scheduling
│   └── DataInitializer.java      # Sample data setup
├── model/
│   ├── entity/                   # JPA entities
│   │   ├── Protocol.java
│   │   ├── YieldSnapshot.java
│   │   └── GasPrice.java
│   ├── dto/                      # API DTOs
│   │   ├── YieldOpportunity.java
│   │   ├── YieldResult.java
│   │   └── OptimizedAllocation.java
│   └── enums/
│       ├── Chain.java
│       └── RiskTolerance.java
├── repository/                   # Data access
├── collector/
│   ├── ProtocolDataCollector.java
│   ├── AaveDataCollector.java    # The Graph integration
│   └── DataCollectionScheduler.java
├── calculator/
│   ├── GasCostCalculator.java    # Gas cost math
│   └── YieldCalculator.java      # APY calculations
├── service/
│   ├── YieldService.java
│   └── OptimizationService.java
├── controller/
│   ├── YieldController.java      # REST endpoints
│   └── HealthController.java
└── exception/
    └── GlobalExceptionHandler.java
```

## Configuration

Key settings in `application.yml`:

```yaml
blockchain:
  arbitrum:
    rpc-url: https://arb1.arbitrum.io/rpc
    gas-price-gwei: 0.1
    eth-price-usd: 3000

subgraph:
  aave-arbitrum: https://api.thegraph.com/subgraphs/name/aave/protocol-v3-arbitrum

scheduler:
  data-collection-rate: 3600000  # 1 hour
```

## Database

**Development**: H2 in-memory database (automatic)

**Production**: PostgreSQL
```yaml
spring:
  profiles:
    active: production
  datasource:
    url: jdbc:postgresql://localhost:5432/yieldoptimizer
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
```

## Future Enhancements

- [ ] Add more protocols (Compound, Uniswap, Yearn)
- [ ] Add more chains (Optimism, Polygon, Base)
- [ ] Real-time gas price fetching
- [ ] Price oracle integration (Chainlink)
- [ ] Portfolio tracking and alerts
- [ ] Historical yield charts

## Technology Stack

- **Java 17** - Modern Java features
- **Spring Boot 3.2** - Application framework
- **Spring Data JPA** - Database access
- **Web3j** - Blockchain interactions
- **WebClient** - Reactive HTTP client
- **The Graph** - Blockchain data indexing
- **H2/PostgreSQL** - Database
- **Lombok** - Reduce boilerplate

## Learning Resources

- [Aave Documentation](https://docs.aave.com/)
- [The Graph Documentation](https://thegraph.com/docs/)
- [Web3j Documentation](https://docs.web3j.io/)
- [Understanding DeFi Yields](https://defillama.com/yields)

## License

MIT License
