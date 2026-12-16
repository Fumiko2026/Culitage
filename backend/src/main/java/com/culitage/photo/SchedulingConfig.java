package com.culitage.photo;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 定期の処理（使われない写真の掃除）。 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfig {
}
