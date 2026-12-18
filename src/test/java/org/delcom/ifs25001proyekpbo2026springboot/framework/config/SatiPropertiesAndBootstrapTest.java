package org.delcom.ifs25001proyekpbo2026springboot.framework.config;

import org.delcom.ifs25001proyekpbo2026springboot.domain.port.AiConfigStore;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.AuthUseCase;
import org.delcom.ifs25001proyekpbo2026springboot.usecase.MasterDataUseCase;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class SatiPropertiesAndBootstrapTest {

    @Test
    void satiPropertiesDbAndSecretAccessors() {
        SatiProperties props = new SatiProperties();
        props.setAppSecretKey("secret-1");
        assertThat(props.getAppSecretKey()).isEqualTo("secret-1");

        props.setDb(new SatiProperties.Db());
        props.getDb().setConnection("pgsql");
        props.getDb().setHost("db.local");
        props.getDb().setPort(5432);
        props.getDb().setDatabase("sati");
        props.getDb().setUsername("u");
        props.getDb().setPassword("p");
        props.getDb().setH2Url("jdbc:h2:mem:x");
        assertThat(props.getDb().getHost()).isEqualTo("db.local");
        assertThat(props.getDb().getPort()).isEqualTo(5432);
        assertThat(props.getDb().getDatabase()).isEqualTo("sati");
        assertThat(props.getDb().getUsername()).isEqualTo("u");
        assertThat(props.getDb().getPassword()).isEqualTo("p");
        assertThat(props.getDb().getH2Url()).isEqualTo("jdbc:h2:mem:x");
        assertThat(props.isPostgres()).isTrue();
        assertThat(props.dbModeLabel()).isEqualTo("PostgreSQL");
    }

    @Test
    void satiPropertiesSupportsEnvPriorityAndDbFallback() {
        SatiProperties props = new SatiProperties();
        assertThat(props.isEnvAiConfigured()).isFalse();
        assertThat(props.isAiConfigured()).isFalse();

        props.applyDbAiConfig("https://delcom.org/api/v1", "db-key-1234", "deepseek-v4-flash", true);
        assertThat(props.isEnvAiConfigured()).isFalse();
        assertThat(props.isAiConfigured()).isTrue();
        assertThat(props.getAiEndpoint()).isEqualTo("https://delcom.org/api/v1");
        assertThat(props.getAiKey()).isEqualTo("db-key-1234");
        assertThat(props.getAiModel()).isEqualTo("deepseek-v4-flash");
        assertThat(props.isAiVision()).isTrue();

        props.setAiModel("env-override-model");
        assertThat(props.getAiModel()).isEqualTo("env-override-model");

        props.setAiEndpoint("https://api.openai.com/v1");
        props.setAiKey("env-key-1234");
        props.setAiVision(false);
        assertThat(props.isEnvAiConfigured()).isTrue();
        assertThat(props.getAiEndpoint()).isEqualTo("https://api.openai.com/v1");
        assertThat(props.getAiKey()).isEqualTo("env-key-1234");
        assertThat(props.getAiModel()).isEqualTo("env-override-model");
        assertThat(props.isAiVision()).isFalse();

        props.applyDbAiConfig(null, null, null, false);
        assertThat(props.isEnvAiConfigured()).isTrue();
    }

    @Test
    void isValidAiConfigValidatesEndpointsAndKeys() {
        assertThat(SatiProperties.isValidAiConfig(null, "k")).isFalse();
        assertThat(SatiProperties.isValidAiConfig("https://host", "")).isFalse();
        assertThat(SatiProperties.isValidAiConfig("https://host", "changeme")).isFalse();
        assertThat(SatiProperties.isValidAiConfig("https:///nohost", "k")).isFalse();
        assertThat(SatiProperties.isValidAiConfig("http://localhost:8080", "k")).isTrue();
        assertThat(SatiProperties.isValidAiConfig("http://127.0.0.1:8080", "k")).isTrue();
        assertThat(SatiProperties.isValidAiConfig("http://remote.test", "k")).isFalse();
        assertThat(SatiProperties.isValidAiConfig("ftp://host", "k")).isFalse();
        assertThat(SatiProperties.isValidAiConfig("http://[bad", "k")).isFalse();
    }

    @Test
    void bootstrapRunnerLoadsStoredAiConfigIntoProperties() {
        AuthUseCase auth = Mockito.mock(AuthUseCase.class);
        MasterDataUseCase master = Mockito.mock(MasterDataUseCase.class);
        AiConfigStore store = Mockito.mock(AiConfigStore.class);
        Mockito.when(store.load()).thenReturn(Optional.of(
                new AiConfigStore.StoredAiConfig("https://delcom.org/api/v1", "stored-key", "deepseek-v4-flash", false)
        ));
        SatiProperties props = new SatiProperties();
        BootstrapRunner runner = new BootstrapRunner(auth, master, store, props);
        runner.run(null);

        assertThat(props.isAiConfigured()).isTrue();
        assertThat(props.getAiEndpoint()).isEqualTo("https://delcom.org/api/v1");
        assertThat(props.getAiKey()).isEqualTo("stored-key");
    }
}
