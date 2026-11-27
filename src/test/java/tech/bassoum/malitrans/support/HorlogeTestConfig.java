package tech.bassoum.malitrans.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Remplace l'horloge système par une horloge réglable, figée au jour de référence des tests. */
@TestConfiguration(proxyBeanMethods = false)
public class HorlogeTestConfig {

    @Bean
    @Primary
    HorlogeTest horlogeTest() {
        return new HorlogeTest(AbstractIntegrationTest.JOUR.atTime(10, 0));
    }
}
