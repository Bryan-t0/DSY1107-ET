package cl.duoc.pedidos360.kafkaadmin.security;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
@Profile("!local")
public class SecurityConfig {

  @Value("${app.jwt.issuer}")
  private String issuer;

  @Value("${app.jwt.client-id}")
  private String clientId;

  @Value("${CORS_ALLOWED_ORIGINS:http://localhost:4200,http://localhost:5173}")
  private String allowedOrigins;

  @Bean
  SecurityFilterChain security(
      HttpSecurity http) throws Exception {

    http
      .csrf(csrf -> csrf.disable())
      .cors(cors ->
        cors.configurationSource(
          corsConfigurationSource()
        )
      )
      .authorizeHttpRequests(auth -> auth
        .requestMatchers(
          HttpMethod.OPTIONS,
          "/**"
        ).permitAll()
        .requestMatchers(
          "/actuator/health"
        ).permitAll()
        .requestMatchers(
          "/datos"
        ).hasRole("APROBADOR")
        .requestMatchers(
          "/pedidos/**"
        ).authenticated()
        .anyRequest().hasRole("APROBADOR")
      )
      .oauth2ResourceServer(oauth ->
        oauth.jwt(jwt ->
          jwt.jwtAuthenticationConverter(
            jwtAuthenticationConverter()
          )
        )
      );

    return http.build();
  }

  @Bean
  CorsConfigurationSource corsConfigurationSource() {

    CorsConfiguration configuration =
        new CorsConfiguration();

    configuration.setAllowedOrigins(
        java.util.Arrays.stream(allowedOrigins.split(","))
            .map(String::trim).filter(origin -> !origin.isEmpty()).toList()
    );

    configuration.setAllowedMethods(
        List.of(
            "GET",
            "POST",
            "PUT",
            "DELETE",
            "OPTIONS"
        )
    );

    configuration.setAllowedHeaders(
        List.of(
            "Authorization",
            "Content-Type"
        )
    );

    configuration.setAllowCredentials(false);

    UrlBasedCorsConfigurationSource source =
        new UrlBasedCorsConfigurationSource();

    source.registerCorsConfiguration(
        "/**",
        configuration
    );

    return source;
  }

  Converter<Jwt, AbstractAuthenticationToken>
      jwtAuthenticationConverter() {

    JwtGrantedAuthoritiesConverter scopeConverter =
        new JwtGrantedAuthoritiesConverter();

    return jwt -> {

      Collection<GrantedAuthority> authorities =
          new ArrayList<>(
              scopeConverter.convert(jwt)
          );

      List<String> groups =
          jwt.getClaimAsStringList(
              "cognito:groups"
          );

      if (groups != null) {
        groups.forEach(group ->
          authorities.add(
            new SimpleGrantedAuthority(
                "ROLE_" + group
            )
          )
        );
      }

      return new JwtAuthenticationToken(
          jwt,
          authorities
      );
    };
  }

  @Bean
  JwtDecoder jwtDecoder() {

    NimbusJwtDecoder decoder =
        (NimbusJwtDecoder)
            JwtDecoders.fromIssuerLocation(
                issuer
            );

    OAuth2TokenValidator<Jwt> defaults =
        JwtValidators
            .createDefaultWithIssuer(
                issuer
            );

    OAuth2TokenValidator<Jwt> clientValidator =
        new JwtClaimValidator<>(
            "client_id",
            claim ->
                clientId.equals(
                    String.valueOf(claim)
                )
        );

    OAuth2TokenValidator<Jwt> audienceValidator =
        new JwtClaimValidator<List<String>>(
            "aud",
            aud ->
                aud == null
                || aud.isEmpty()
                || aud.contains(clientId)
        );

    OAuth2TokenValidator<Jwt> tokenUseValidator =
        new JwtClaimValidator<String>("token_use", "access"::equals);

    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            defaults,
            clientValidator,
            audienceValidator,
            tokenUseValidator
        )
    );

    return decoder;
  }
}
