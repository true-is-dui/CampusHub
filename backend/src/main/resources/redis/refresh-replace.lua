local revoke = KEYS[2] and (redis.call('HGET', KEYS[2], 'current') == ARGV[4]
        or redis.call('HEXISTS', KEYS[2], 'used:' .. ARGV[4]) == 1)
redis.call('HSET', KEYS[1], 'current', ARGV[1], 'userId', ARGV[2], 'expiresAt', ARGV[3])
redis.call('PEXPIREAT', KEYS[1], ARGV[3])
if revoke then
    redis.call('DEL', KEYS[2])
    return 'REVOKED'
end
return 'OK'
