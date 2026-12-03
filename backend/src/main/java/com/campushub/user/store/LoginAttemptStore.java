package com.campushub.user.store;

import com.campushub.common.error.BusinessException;
import com.campushub.common.enums.ErrorCode;
import com.campushub.common.error.LoginRateLimitException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class LoginAttemptStore {
    private static final String PREFIX = "campushub:login:";
    private static final int IP_LIMIT = 120;
    private static final int FAILURE_LIMIT = 5;
    private static final Duration IP_WINDOW = Duration.ofMinutes(1);
    private static final Duration FAILURE_WINDOW = Duration.ofMinutes(10);
    private static final Duration COOLDOWN = Duration.ofMinutes(1);
    private static final DefaultRedisScript<Long> IP_REQUEST = script("ip-request");
    private static final DefaultRedisScript<Long> ACCOUNT_CHECK = script("account-check");
    private static final DefaultRedisScript<Long> ACCOUNT_FAILURE = script("account-failure");
    private final StringRedisTemplate redis;

    public void checkIp(String address) {
        checkWait(execute(IP_REQUEST, PREFIX + "ip:" + address,
                Integer.toString(IP_LIMIT), Long.toString(IP_WINDOW.toMillis())));
    }

    public void checkAccount(String account) {
        checkWait(execute(ACCOUNT_CHECK, accountKey(account)));
    }

    public void recordFailure(String account) {
        checkWait(execute(ACCOUNT_FAILURE, accountKey(account), Integer.toString(FAILURE_LIMIT),
                Long.toString(FAILURE_WINDOW.toMillis()), Long.toString(COOLDOWN.toMillis())));
    }

    public void clearFailures(String account) {
        try {
            redis.delete(accountKey(account));
        } catch (RedisConnectionFailureException | QueryTimeoutException exception) {
            throw new BusinessException(ErrorCode.AUTH_SERVICE_UNAVAILABLE);
        }
    }

    private long execute(DefaultRedisScript<Long> script, String key, String... arguments) {
        try {
            return redis.execute(script, List.of(key), (Object[]) arguments);
        } catch (RedisConnectionFailureException | QueryTimeoutException exception) {
            throw new BusinessException(ErrorCode.AUTH_SERVICE_UNAVAILABLE);
        }
    }

    private static void checkWait(long milliseconds) {
        if (milliseconds > 0) throw new LoginRateLimitException((milliseconds + 999) / 1000);
    }

    private static String accountKey(String account) {
        try {
            return PREFIX + "account:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(account.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static DefaultRedisScript<Long> script(String name) {
        var script = new DefaultRedisScript<Long>();
        script.setLocation(new ClassPathResource("redis/login-" + name + ".lua"));
        script.setResultType(Long.class);
        return script;
    }
}
