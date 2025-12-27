package com.portfolio.yieldoptimizer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.portfolio.yieldoptimizer.model.dto.CalculationRequest;
import com.portfolio.yieldoptimizer.model.dto.OptimizedAllocation;
import com.portfolio.yieldoptimizer.model.dto.YieldOpportunity;
import com.portfolio.yieldoptimizer.model.dto.YieldResult;
import com.portfolio.yieldoptimizer.model.entity.Protocol;
import com.portfolio.yieldoptimizer.model.entity.YieldSnapshot;
import com.portfolio.yieldoptimizer.model.enums.Chain;
import com.portfolio.yieldoptimizer.model.enums.ProtocolType;
import com.portfolio.yieldoptimizer.repository.GasPriceRepository;
import com.portfolio.yieldoptimizer.repository.ProtocolRepository;
import com.portfolio.yieldoptimizer.repository.YieldSnapshotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.portfolio.yieldoptimizer.model.entity.GasPrice;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for the DeFi Yield Optimizer.
 *
 * These tests verify the full flow:
 * 1. Data stored in database
 * 2. Calculations applied correctly
 * 3. API returns expected responses
 *
 * Uses H2 in-memory database for isolation.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class YieldOptimizerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ProtocolRepository protocolRepository;

    @Autowired
    private YieldSnapshotRepository snapshotRepository;

    @Autowired
    private GasPriceRepository gasPriceRepository;

    private Protocol testProtocol;

    @BeforeEach
    void setUp() {
        // Clean up
        snapshotRepository.deleteAll();
        gasPriceRepository.deleteAll();
        protocolRepository.deleteAll();

        // Create test gas prices
        gasPriceRepository.save(GasPrice.builder()
                .chain(Chain.ARBITRUM)
                .gasPriceGwei(new BigDecimal("0.1"))
                .ethPriceUsd(new BigDecimal("3000"))
                .timestamp(Instant.now())
                .source("test")
                .build());

        gasPriceRepository.save(GasPrice.builder()
                .chain(Chain.ETHEREUM)
                .gasPriceGwei(new BigDecimal("30"))
                .ethPriceUsd(new BigDecimal("3000"))
                .timestamp(Instant.now())
                .source("test")
                .build());

        gasPriceRepository.save(GasPrice.builder()
                .chain(Chain.OPTIMISM)
                .gasPriceGwei(new BigDecimal("0.001"))
                .ethPriceUsd(new BigDecimal("3000"))
                .timestamp(Instant.now())
                .source("test")
                .build());

        // Create test protocol
        testProtocol = protocolRepository.save(Protocol.builder()
                .name("Test Aave")
                .chain(Chain.ARBITRUM)
                .type(ProtocolType.LENDING)
                .contractAddress("0x1234567890123456789012345678901234567890")
                .active(true)
                .build());

        // Create test yield snapshot
        snapshotRepository.save(YieldSnapshot.builder()
                .protocol(testProtocol)
                .token("USDC")
                .tokenAddress("0xABCDEF1234567890ABCDEF1234567890ABCDEF12")
                .apy(new BigDecimal("5.00"))
                .borrowApy(new BigDecimal("7.50"))
                .utilizationRate(new BigDecimal("70.00"))
                .liquidity(new BigDecimal("10000000"))
                .tvl(new BigDecimal("50000000"))
                .timestamp(Instant.now())
                .source("test")
                .build());
    }

    @Test
    @DisplayName("Health endpoint should return UP status")
    void healthEndpointShouldReturnUp() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    @DisplayName("Should return current yields with real APY calculations")
    void shouldReturnCurrentYieldsWithRealApy() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/yields/current")
                        .param("chain", "arbitrum")
                        .param("amount", "2000")
                        .param("timeHorizon", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andReturn();

        String json = result.getResponse().getContentAsString();
        List<YieldOpportunity> opportunities = objectMapper.readValue(json,
                objectMapper.getTypeFactory().constructCollectionType(List.class, YieldOpportunity.class));

        assertFalse(opportunities.isEmpty(), "Should return at least one opportunity");

        YieldOpportunity opp = opportunities.get(0);
        assertEquals("USDC", opp.getToken());
        assertNotNull(opp.getNominalApy());
        assertNotNull(opp.getRealApy());
        assertNotNull(opp.getGasCostUsd());
        assertNotNull(opp.getBreakevenDays());

        // Real APY should be less than nominal (gas costs reduce yield)
        assertTrue(opp.getRealApy().compareTo(opp.getNominalApy()) <= 0,
                "Real APY should be <= nominal APY");
    }

    @Test
    @DisplayName("Should return optimized allocation for $2000 portfolio")
    void shouldReturnOptimizedAllocation() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/yields/optimize")
                        .param("amount", "2000")
                        .param("timeHorizon", "30")
                        .param("riskTolerance", "LOW"))
                .andExpect(status().isOk())
                .andReturn();

        String json = result.getResponse().getContentAsString();
        OptimizedAllocation allocation = objectMapper.readValue(json, OptimizedAllocation.class);

        assertNotNull(allocation);
        assertNotNull(allocation.getSummary());
        assertEquals(0, new BigDecimal("2000").compareTo(allocation.getSummary().getTotalAmount()),
                "Total amount should be 2000");

        // For small portfolio, should recommend single position
        assertNotNull(allocation.getAllocations());

        // Should have portfolio metrics
        assertNotNull(allocation.getPortfolioMetrics());
    }

    @Test
    @DisplayName("Should calculate real yield for specific inputs")
    void shouldCalculateRealYield() throws Exception {
        CalculationRequest request = CalculationRequest.builder()
                .nominalApy(new BigDecimal("5.00"))
                .depositAmount(new BigDecimal("2000"))
                .timeHorizonDays(30)
                .chain("arbitrum")
                .includeApprovalCost(true)
                .build();

        MvcResult result = mockMvc.perform(post("/api/yields/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn();

        String json = result.getResponse().getContentAsString();
        YieldResult yieldResult = objectMapper.readValue(json, YieldResult.class);

        assertNotNull(yieldResult);
        assertEquals(new BigDecimal("5.00"), yieldResult.getNominalApy());
        assertNotNull(yieldResult.getRealApy());
        assertNotNull(yieldResult.getBreakevenDays());
        assertNotNull(yieldResult.getTotalGasCostUsd());
        assertNotNull(yieldResult.getRecommendation());

        // For Arbitrum with low gas, should be profitable
        assertTrue(yieldResult.getProfitableForTimeHorizon(),
                "Should be profitable on Arbitrum over 30 days");
    }

    @Test
    @DisplayName("Should compare gas costs across chains")
    void shouldCompareGasCosts() throws Exception {
        mockMvc.perform(get("/api/gas/compare"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.arbitrum").exists())
                .andExpect(jsonPath("$.recommendation").exists());
    }

    @Test
    @DisplayName("Should validate calculation request")
    void shouldValidateCalculationRequest() throws Exception {
        // Invalid request with negative APY
        CalculationRequest request = CalculationRequest.builder()
                .nominalApy(new BigDecimal("-5.00"))
                .depositAmount(new BigDecimal("2000"))
                .timeHorizonDays(30)
                .chain("arbitrum")
                .build();

        mockMvc.perform(post("/api/yields/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Should return yield summary statistics")
    void shouldReturnYieldSummary() throws Exception {
        mockMvc.perform(get("/api/yields/summary")
                        .param("chain", "arbitrum"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.averageApy").exists())
                .andExpect(jsonPath("$.maxApy").exists())
                .andExpect(jsonPath("$.minApy").exists());
    }

    @Test
    @DisplayName("Full flow: Get opportunities, calculate, and verify profitability")
    void fullFlowTest() throws Exception {
        // Step 1: Get current yields
        MvcResult yieldsResult = mockMvc.perform(get("/api/yields/current")
                        .param("amount", "2000")
                        .param("timeHorizon", "30"))
                .andExpect(status().isOk())
                .andReturn();

        List<YieldOpportunity> opportunities = objectMapper.readValue(
                yieldsResult.getResponse().getContentAsString(),
                objectMapper.getTypeFactory().constructCollectionType(List.class, YieldOpportunity.class));

        assertFalse(opportunities.isEmpty());
        YieldOpportunity bestOpp = opportunities.get(0);

        // Step 2: Calculate for this specific opportunity
        CalculationRequest calcRequest = CalculationRequest.builder()
                .nominalApy(bestOpp.getNominalApy())
                .depositAmount(new BigDecimal("2000"))
                .timeHorizonDays(30)
                .chain("arbitrum")
                .build();

        MvcResult calcResult = mockMvc.perform(post("/api/yields/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(calcRequest)))
                .andExpect(status().isOk())
                .andReturn();

        YieldResult calculation = objectMapper.readValue(
                calcResult.getResponse().getContentAsString(), YieldResult.class);

        // Step 3: Verify the numbers make sense
        // Expected yield for 30 days at 5% APY on $2000: ~$8.22
        assertTrue(calculation.getExpectedYieldUsd().compareTo(new BigDecimal("5")) > 0,
                "Expected yield should be > $5");
        assertTrue(calculation.getExpectedYieldUsd().compareTo(new BigDecimal("15")) < 0,
                "Expected yield should be < $15");

        // Gas on Arbitrum should be low
        assertTrue(calculation.getTotalGasCostUsd().compareTo(new BigDecimal("5")) < 0,
                "Arbitrum gas should be < $5");

        // Should be profitable
        assertTrue(calculation.getRealYieldUsd().compareTo(BigDecimal.ZERO) > 0,
                "Real yield should be positive on Arbitrum");
    }
}
