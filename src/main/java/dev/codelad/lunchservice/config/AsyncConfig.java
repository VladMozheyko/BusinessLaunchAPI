package dev.codelad.lunchservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Конфигурация асинхронных задач для LunchService.
 * 
 * Содержит dedicated thread pool для обработки уведомлений.
 * Это позволяет не блокировать основной поток обработки запросов.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    /**
     * Thread pool для обработки уведомлений.
     * 
     * Параметры:
     * - corePoolSize: 2 (базовое количество потоков)
     * - maxPoolSize: 5 (максимальное количество потоков)
     * - queueCapacity: 100 (ёмкость очереди)
     * - threadNamePrefix: "notification-" (префикс для идентификации в тредах)
     * - rejectedExecutionHandler: CallerRunsPolicy (backpressure)
     */
    @Bean(name = "notificationExecutor")
    public Executor notificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(5);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("notification-");
        executor.setRejectedExecutionHandler(new java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy());
        executor.setAwaitTerminationSeconds(60);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAllowCoreThreadTimeOut(false);
        executor.initialize();
        return executor;
    }
}
