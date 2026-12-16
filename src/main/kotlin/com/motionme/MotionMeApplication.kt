package com.motionme

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

// Auth e 100% JWT: sem usuario/senha padrao gerado pelo Spring (que seria impresso no log).
@SpringBootApplication(exclude = [UserDetailsServiceAutoConfiguration::class])
@ConfigurationPropertiesScan
@EnableScheduling
class MotionMeApplication

fun main(args: Array<String>) {
    runApplication<MotionMeApplication>(*args)
}
