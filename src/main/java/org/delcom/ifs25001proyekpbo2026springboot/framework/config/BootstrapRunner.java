package org.delcom.ifs25001proyekpbo2026springboot.framework.config;

import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiConfigStore;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.AuthUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.MasterDataUseCase;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class BootstrapRunner implements ApplicationRunner {
    private final AuthUseCase authUseCase;
    private final MasterDataUseCase masterDataUseCase;
    private final AiConfigStore aiConfigStore;
    private final SatiProperties properties;

    public BootstrapRunner(
            AuthUseCase authUseCase,
            MasterDataUseCase masterDataUseCase,
            AiConfigStore aiConfigStore,
            SatiProperties properties
    ) {
        this.authUseCase = authUseCase;
        this.masterDataUseCase = masterDataUseCase;
        this.aiConfigStore = aiConfigStore;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        aiConfigStore.load().ifPresent(cfg ->
                properties.applyDbAiConfig(cfg.endpoint(), cfg.apiKey(), cfg.model(), cfg.vision())
        );
        authUseCase.seedDefaultUsers(
                properties.getRootUsername(),
                properties.getRootPassword(),
                properties.getRootName(),
                properties.isDemoEnabled(),
                properties.getDemoAccessCode()
        );
        masterDataUseCase.seedSampleDataIfEmpty(properties.isDemoEnabled());
    }
}
