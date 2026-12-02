package com.ryoo.payment_gateway.config;

import com.querydsl.jpa.impl.JPAQueryFactory;
import jakarta.persistence.EntityManager;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods = false)
class QuerydslConfiguration {
  @Bean
  JPAQueryFactory queryFactory(EntityManager manager) {
    return new JPAQueryFactory(manager);
  }
}
