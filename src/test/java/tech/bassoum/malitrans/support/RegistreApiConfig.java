package tech.bassoum.malitrans.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;

/** Branche le RegistreApi sur tous les appels MockMvc et déclare les endpoints de l'application. */
@TestConfiguration(proxyBeanMethods = false)
public class RegistreApiConfig {

    @Bean
    MockMvcBuilderCustomizer registreApiCustomizer(RequestMappingHandlerMapping requestMappingHandlerMapping) {
        List<String> endpoints = requestMappingHandlerMapping.getHandlerMethods().keySet().stream()
                .filter(info -> info.getPathPatternsCondition() != null)
                .flatMap(info -> info.getMethodsCondition().getMethods().stream()
                        .flatMap(m -> info.getPathPatternsCondition().getPatternValues().stream().map(p -> m.name() + " " + p)))
                .filter(e -> e.contains(" /api/"))
                .toList();
        RegistreApi.declarer(endpoints);
        return builder -> builder.alwaysDo(RegistreApi::enregistrer);
    }
}
