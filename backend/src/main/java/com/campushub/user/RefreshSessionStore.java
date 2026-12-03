package com.campushub.user;

import com.campushub.common.error.BusinessException;
import com.campushub.common.error.ErrorCode;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

/** 刷新会话的过期、轮换和撤销均由 Redis 原子执行。 */
@Repository
@RequiredArgsConstructor
public class RefreshSessionStore {
    private static final String PREFIX = "campushub:refresh:";
    private static final DefaultRedisScript<String> CREATE = script("create");
    private static final DefaultRedisScript<String> VALIDATE = script("validate");
    private static final DefaultRedisScript<String> ROTATE = script("rotate");
    private static final DefaultRedisScript<String> REVOKE = script("revoke");
    private final StringRedisTemplate redis;

    public record Session(long userId, Instant expiresAt) {}

    public void create(RefreshCredential credential, long userId, Instant expiresAt) {
        execute(CREATE, credential.sessionId(), credential.hash(), Long.toString(userId),
                Long.toString(expiresAt.toEpochMilli()));
    }

    public Session validate(RefreshCredential credential) {
        String value = execute(VALIDATE, credential.sessionId(), credential.hash());
        if (value == null) throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        String[] fields = value.split(":");
        return new Session(Long.parseLong(fields[0]), Instant.ofEpochMilli(Long.parseLong(fields[1])));
    }

    public void rotate(RefreshCredential previous, RefreshCredential next) {
        if (execute(ROTATE, previous.sessionId(), previous.hash(), next.hash()) == null) {
            throw new BusinessException(ErrorCode.AUTHENTICATION_REQUIRED);
        }
    }

    public void revoke(RefreshCredential credential) {
        execute(REVOKE, credential.sessionId(), credential.hash());
    }

    private String execute(DefaultRedisScript<String> script, String sessionId, String... arguments) {
        try {
            return redis.execute(script, List.of(PREFIX + sessionId), (Object[]) arguments);
        } catch (RedisConnectionFailureException | QueryTimeoutException exception) {
            throw new BusinessException(ErrorCode.AUTH_SERVICE_UNAVAILABLE);
        }
    }

    private static DefaultRedisScript<String> script(String name) {
        var script = new DefaultRedisScript<String>();
        script.setLocation(new ClassPathResource("redis/refresh-" + name + ".lua"));
        script.setResultType(String.class);
        return script;
    }
}
