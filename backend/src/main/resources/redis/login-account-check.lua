if redis.call('GET', KEYS[1]) == 'cooldown' then
    return redis.call('PTTL', KEYS[1])
end
return 0
