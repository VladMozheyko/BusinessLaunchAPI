package dev.codelad.lunchservice;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Базовая аннотация для интеграционных тестов.
 * Используется как фундамент для тестов всех контроллеров.
 * <p>
 * Пример использования:
 * <pre>
 * {@code @BaseIntegrationTest}
 * class SomeControllerTest {
 *     // тесты
 * }
 * </pre>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@ActiveProfiles("test")
public @interface BaseIntegrationTest {
}
