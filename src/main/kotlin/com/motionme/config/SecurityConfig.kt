package com.motionme.config

import com.motionme.security.JwtAuthFilter
import com.motionme.security.JwtService
import com.motionme.security.ClientIp
import com.motionme.security.OpsAuthFilter
import com.motionme.security.RateLimitFilter
import com.motionme.security.RateLimitStore
import com.motionme.security.UserRateLimitFilter
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.config.Customizer
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.CorsConfigurationSource
import org.springframework.web.cors.UrlBasedCorsConfigurationSource

@Configuration
@EnableWebSecurity
class SecurityConfig(private val props: AppProperties) {

    /** IP do cliente (assinado pelo BFF quando configurado): usado nos limites e na prova de consentimento. */
    @Bean
    fun clientIp(): ClientIp = ClientIp(props.bffSharedSecret)

    @Bean
    fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder(12)

    @Bean
    fun filterChain(http: HttpSecurity, jwt: JwtService, limits: RateLimitStore): SecurityFilterChain {
        http
            .csrf { it.disable() } // API stateless com Bearer token, sem cookies de sessao
            .cors(Customizer.withDefaults())
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .headers { h ->
                h.contentSecurityPolicy { it.policyDirectives("default-src 'none'; frame-ancestors 'none'") }
                h.frameOptions { it.deny() }
                h.httpStrictTransportSecurity { it.includeSubDomains(true).maxAgeInSeconds(31_536_000) }
                h.referrerPolicy { it.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER) }
            }
            .authorizeHttpRequests {
                it.requestMatchers("/api/v1/auth/**", "/api/v1/webhooks/stripe", "/actuator/health", "/actuator/health/**")
                    .permitAll()
                    // Catalogo e precos: leitura publica, sem dados de utilizador (o custo tem de ser visivel antes da conta).
                    .requestMatchers(HttpMethod.GET, "/api/v1/templates", "/api/v1/coin-packages", "/api/v1/pricing", "/api/v1/features", "/api/v1/public/share/*").permitAll()
                    .requestMatchers("/api/v1/ops", "/api/v1/ops/**").hasRole("OPS")
                    .anyRequest().authenticated()
            }
            .exceptionHandling { it.authenticationEntryPoint(HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)) }
            .addFilterBefore(RateLimitFilter(limits, clientIp()), UsernamePasswordAuthenticationFilter::class.java)
            .addFilterBefore(JwtAuthFilter(jwt), UsernamePasswordAuthenticationFilter::class.java)
            .addFilterAfter(UserRateLimitFilter(limits), JwtAuthFilter::class.java)
            .addFilterAfter(OpsAuthFilter(props.ops.apiSecret), UserRateLimitFilter::class.java)
        return http.build()
    }

    @Bean
    fun corsConfigurationSource(): CorsConfigurationSource {
        require(props.cors.allowedOrigins.none { it.trim() == "*" }) { "CORS_ALLOWED_ORIGINS must not contain '*'" }
        val cfg = CorsConfiguration().apply {
            allowedOrigins = props.cors.allowedOrigins.map { it.trim() }.filter { it.isNotEmpty() }
            allowedMethods = listOf("GET", "POST", "OPTIONS")
            allowedHeaders = listOf("Authorization", "Content-Type")
            maxAge = 3600
        }
        return UrlBasedCorsConfigurationSource().apply { registerCorsConfiguration("/**", cfg) }
    }
}
