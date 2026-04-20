package com.example.gatewayFinal.Config;

import com.example.gatewayFinal.DTO.MetaData;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.requestreply.ReplyingKafkaTemplate;

@Configuration
public class KafkaConfig {
    @Bean
    public KafkaTemplate<String, MetaData> kafkaTemplate(
            ProducerFactory<String, MetaData> producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }
}
