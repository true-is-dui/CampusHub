package com.campushub.config;

import com.campushub.common.enums.ErrorCode;
import com.campushub.common.web.ErrorResponse;
import com.campushub.common.web.RequestIdFilter;
import com.campushub.user.controller.AuthController;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.customizers.PropertyCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI campusHubOpenApi() {
        Components components = new Components().addSecuritySchemes("bearerAuth",
                new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT"));
        ModelConverters.getInstance(true).readAll(ErrorResponse.class).forEach(components::addSchemas);
        return new OpenAPI()
                .info(new Info().title("CampusHub API").version("v1")
                        .description("校园代取服务接口。由 Controller、DTO 和校验声明生成。"))
                .addServersItem(new Server().url("/api/v1"))
                .components(components);
    }

    /** 补充表单必填约束及统一异常处理器的公共错误响应。 */
    @Bean
    OperationCustomizer operationContract() {
        return (operation, handlerMethod) -> {
            if (handlerMethod.getBeanType() == AuthController.class
                    && handlerMethod.hasMethodAnnotation(PostMapping.class)) {
                operation.addParametersItem(new Parameter()
                        .name("X-XSRF-TOKEN").in("header").required(true)
                        .description("XSRF-TOKEN Cookie 中的 CSRF 令牌")
                        .schema(new Schema<>().type("string")));
            }
            if (operation.getParameters() != null) {
                operation.getParameters().forEach(parameter -> {
                    Schema<?> schema = parameter.getSchema();
                    if (schema != null && ("string".equals(schema.getType())
                            || (schema.getTypes() != null && schema.getTypes().contains("string")))) {
                        schema.setExclusiveMinimumValue(null);
                        schema.setMinimum(null);
                    }
                });
            }
            // Springdoc 合并表单与文件时遗漏文本字段的 required，沿用模型解析器的校验元数据补充。
            var body = operation.getRequestBody();
            if (body != null && body.getContent() != null && body.getContent().containsKey("multipart/form-data")) {
                var form = body.getContent().get("multipart/form-data").getSchema();
                for (var parameter : handlerMethod.getMethodParameters()) {
                    if (parameter.hasParameterAnnotation(ModelAttribute.class)) {
                        Schema<?> model = ModelConverters.getInstance(true).resolveAsResolvedSchema(
                                new AnnotatedType(parameter.getParameterType())).schema;
                        if (model.getRequired() != null) {
                            model.getRequired().forEach(form::addRequiredItem);
                        }
                    }
                    RequestPart part = parameter.getParameterAnnotation(RequestPart.class);
                    if (part != null && part.required()) {
                        body.setRequired(true);
                    }
                }
            }
            if (handlerMethod.getReturnType().getParameterType() == com.campushub.common.web.ApiResponse.class) {
                operation.getResponses().values().forEach(response -> {
                    if (response.getContent() != null && response.getContent().containsKey("*/*")) {
                        var json = response.getContent().remove("*/*");
                        response.getContent().addMediaType("application/json", json);
                    }
                });
            }
            for (ErrorCode error : ErrorCode.values()) {
                if (error == ErrorCode.LOGIN_RATE_LIMITED && !(handlerMethod.getBeanType() == AuthController.class
                        && "login".equals(handlerMethod.getMethod().getName()))) continue;
                operation.getResponses().addApiResponse(Integer.toString(error.getHttpStatus().value()),
                        new ApiResponse().description(error.getHttpStatus().getReasonPhrase())
                                .content(new Content().addMediaType("application/json", new MediaType()
                                        .schema(new Schema<>().$ref("#/components/schemas/ErrorResponse")))));
            }
            if (operation.getResponses().containsKey("429")) {
                operation.getResponses().get("429").addHeaderObject("Retry-After",
                        new Header().required(true).description("再次尝试登录前应等待的整数秒数")
                                .schema(new Schema<>().types(Set.of("integer")).format("int64")
                                        .minimum(java.math.BigDecimal.ONE)));
            }
            operation.getResponses().values().forEach(response -> response.addHeaderObject(RequestIdFilter.HEADER,
                    new Header().description("服务端生成的请求编号，与 JSON 响应中的 requestId 一致")
                            .schema(new Schema<>().type("string").format("uuid"))));
            return operation;
        };
    }

    @Bean
    PropertyCustomizer voidPropertySchema() {
        return (schema, type) -> {
            var javaType = Json.mapper().constructType(type.getType());
            return javaType.hasRawClass(Void.class)
                    ? new Schema<>().types(Set.of("null")).description("该操作无业务数据") : schema;
        };
    }

    @Bean
    OpenApiCustomizer schemaNullability() {
        return api -> {
            for (Schema<?> model : api.getComponents().getSchemas().values()) {
                if (model.getProperties() == null) continue;
                model.getProperties().replaceAll((name, property) -> {
                    if (property.getTypes() == null || !property.getTypes().contains("null")) return property;
                    // 生成器把可空引用输出为 type:null + $ref，改为引用与 null 的联合。
                    if (property.get$ref() != null) {
                        return new Schema<>().anyOf(List.of(new Schema<>().$ref(property.get$ref()),
                                new Schema<>().types(Set.of("null"))));
                    }
                    // 可空枚举还需在 enum 集合中允许 null。
                    if (property.getEnum() != null && !property.getEnum().contains(null)) property.addEnumItemObject(null);
                    return property;
                });
            }
        };
    }
}
