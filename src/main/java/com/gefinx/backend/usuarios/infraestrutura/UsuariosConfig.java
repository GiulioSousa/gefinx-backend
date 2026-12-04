package com.gefinx.backend.usuarios.infraestrutura;

import com.gefinx.backend.usuarios.aplicacao.PropriedadesSessao;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PropriedadesSessao.class)
public class UsuariosConfig {
}
