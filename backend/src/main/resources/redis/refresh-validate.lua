local current = redis.call('HGET', KEYS[1], 'current')
if not current then return nil end
if current ~= ARGV[1] then
    if redis.call('HEXISTS', KEYS[1], 'used:' .. ARGV[1]) == 1 then
        redis.call('DEL', KEYS[1])
        return 'REVOKED'
    end
    return nil
end
return redis.call('HGET', KEYS[1], 'userId') .. ':' .. redis.call('HGET', KEYS[1], 'expiresAt')
