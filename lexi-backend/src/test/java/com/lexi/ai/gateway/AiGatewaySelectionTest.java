package com.lexi.ai.gateway;

import com.lexi.ai.adapter.deepseek.DeepSeekAiAdapter;
import com.lexi.ai.adapter.fake.FakeAiGateway;
import com.lexi.ai.error.AiErrorMapper;
import com.lexi.ai.observability.AiUsageLogger;
import com.lexi.config.AiProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class AiGatewaySelectionTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(AiProperties.class)
  static class TestConfig {
  }

  private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
      .withUserConfiguration(
          TestConfig.class,
          AiErrorMapper.class,
          AiUsageLogger.class,
          FakeAiGateway.class,
          DeepSeekAiAdapter.class);

  @Test
  @DisplayName("Khi không có cấu hình adapter thì mặc định chọn FakeAiGateway")
  void shouldDefaultToFakeGatewayWhenPropertyNotSet() {
    contextRunner
        .withPropertyValues(
            "lexi.ai.base-url=https://api.deepseek.com",
            "lexi.ai.model=deepseek-chat",
            "lexi.ai.timeout=30s")
        .run(context -> {
          assertThat(context).hasSingleBean(AiGateway.class);
          assertThat(context).hasSingleBean(FakeAiGateway.class);
          assertThat(context).doesNotHaveBean(DeepSeekAiAdapter.class);
        });
  }

  @Test
  @DisplayName("Khi cấu hình lexi.ai.adapter=deepseek thì chọn DeepSeekAiAdapter và hủy FakeAiGateway")
  void shouldSelectDeepSeekAdapterWhenConfigured() {
    contextRunner
        .withPropertyValues(
            "lexi.ai.adapter=deepseek",
            "lexi.ai.api-key=test-key-123",
            "lexi.ai.base-url=https://api.deepseek.com",
            "lexi.ai.model=deepseek-chat",
            "lexi.ai.timeout=30s")
        .run(context -> {
          assertThat(context).hasSingleBean(AiGateway.class);
          assertThat(context).hasSingleBean(DeepSeekAiAdapter.class);
          assertThat(context).doesNotHaveBean(FakeAiGateway.class);
          AiProperties props = context.getBean(AiProperties.class);
          assertThat(props.toString()).doesNotContain("test-key-123");
          assertThat(props.toString()).contains("***");
        });
  }
}
