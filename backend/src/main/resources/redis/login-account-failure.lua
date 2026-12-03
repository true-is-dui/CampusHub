if redis.call('GET', KEYS[1]) == 'cooldown' then
    return redis.call('PTTL', KEYS[1])
end
local failures = redis.call('INCR', KEYS[1])
if failures >= tonumber(ARGV[1]) then
    redis.call('SET', KEYS[1], 'cooldown', 'PX', ARGV[3])
    return tonumber(ARGV[3])
end
if failures == 1 then
    redis.call('PEXPIRE', KEYS[1], ARGV[2])
end
return 0
