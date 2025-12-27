package com.portfolio.yieldoptimizer.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.util.concurrent.Executor;

/**
 * Configuration for scheduled tasks and async execution.
 *
 * This application runs periodic tasks:
 * 1. Data Collection: Fetches yield data from protocols every hour
 * 2. Gas Price Updates: Updates gas prices every 15 minutes
 * 3. Data Cleanup: Removes old snapshots daily
 *
 * Why async execution matters:
 * - API calls to The Graph can be slow (2-5 seconds)
 * - Multiple protocol collectors can run in parallel
 * - Main application thread stays responsive
 *
 * Thread Pool Sizing:
 * - Core pool: 4 threads (handles normal load)
 * - Max pool: 8 threads (handles bursts)
 * - Queue capacity: 100 (buffer for task queuing)
 */
@Configuration
@EnableAsync
public class SchedulingConfig implements AsyncConfigurer {

    private static final Logger log = LoggerFactory.getLogger(SchedulingConfig.class);

    /**
     * Thread pool for scheduled tasks.
     *
     * @return Configured task scheduler
     */
    @Bean
    public ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();

        // Pool size of 4 is enough for our scheduled tasks
        scheduler.setPoolSize(4);

        // Thread name prefix for easy identification in logs
        scheduler.setThreadNamePrefix("yield-scheduler-");

        // Don't wait for tasks to complete on shutdown
        scheduler.setWaitForTasksToCompleteOnShutdown(false);

        // Error handler for scheduled tasks
        scheduler.setErrorHandler(throwable -> {
            log.error("Error in scheduled task: {}", throwable.getMessage(), throwable);
        });

        scheduler.initialize();
        return scheduler;
    }

    /**
     * Thread pool for async method execution.
     * Used when @Async annotation is applied to methods.
     *
     * @return Configured task executor
     */
    @Bean(name = "asyncExecutor")
    public Executor asyncExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        // Start with 4 threads
        executor.setCorePoolSize(4);

        // Allow up to 8 threads during high load
        executor.setMaxPoolSize(8);

        // Queue up to 100 tasks before rejecting
        executor.setQueueCapacity(100);

        // Thread naming for debugging
        executor.setThreadNamePrefix("yield-async-");

        // Keep idle threads alive for 60 seconds
        executor.setKeepAliveSeconds(60);

        // Initialize the executor
        executor.initialize();

        return executor;
    }

    /**
     * Configure the default async executor.
     */
    @Override
    public Executor getAsyncExecutor() {
        return asyncExecutor();
    }

    /**
     * Handle uncaught exceptions in async methods.
     */
    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (throwable, method, params) -> {
            log.error("Async method {} threw exception: {}",
                    method.getName(), throwable.getMessage(), throwable);
        };
    }
}
