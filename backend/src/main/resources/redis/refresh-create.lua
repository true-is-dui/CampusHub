redis.call('HSET', KEYS[1], 'current', ARGV[1], 'userId', ARGV[2], 'expiresAt', ARGV[3])
redis.call('PEXPIREAT', KEYS[1], ARGV[3])
return 'OK'
