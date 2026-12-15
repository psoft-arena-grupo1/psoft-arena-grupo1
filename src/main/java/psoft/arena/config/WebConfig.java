package psoft.arena.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final ControleAcessoEstudante controleAcessoEstudante;

    public WebConfig(ControleAcessoEstudante controleAcessoEstudante) {
        this.controleAcessoEstudante = controleAcessoEstudante;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(controleAcessoEstudante)
                .addPathPatterns("/estudantes/*/atividades/**", "/estudantes/*/submissoes/**",
                        "/estudantes/*/turmas/**", "/estudantes/*/feedbacks/**");
    }
}
