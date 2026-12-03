if redis.call('HGET', KEYS[1], 'current') == ARGV[1]
        or redis.call('HEXISTS', KEYS[1], 'used:' .. ARGV[1]) == 1 then
    redis.call('DEL', KEYS[1])
    return 'REVOKED'
end
return nil
