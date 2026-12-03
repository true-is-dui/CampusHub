if redis.call('HGET', KEYS[1], 'userId') ~= ARGV[1] then return nil end
return redis.call('HGET', KEYS[1], 'expiresAt')
