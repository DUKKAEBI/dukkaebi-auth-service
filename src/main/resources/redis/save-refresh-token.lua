-- KEYS: refresh hashes, readable sessions, new digest lookup, [old digest lookup]
-- ARGV: session id, owner, next digest, roles, lifetime in seconds, [previous digest]
local sid, owner, nextDigest, roles, ttl = unpack(ARGV)
local current = redis.call('HGET', KEYS[1], sid)

if ARGV[6] then
    -- Only a known token for this login can revoke its successor.
    if not current or redis.call('GET', KEYS[4]) ~= owner then
        return 0
    end
    if current ~= ARGV[6] then
        redis.call('HDEL', KEYS[1], sid)
        redis.call('HDEL', KEYS[2], sid)
        return 0
    end
elseif current then
    return 0
end

-- Retain the preceding digest lookup until its original expiry for replay detection.
if not redis.call('SET', KEYS[3], owner, 'NX', 'EX', ttl) then
    return 0
end
redis.call('HSET', KEYS[1], sid, nextDigest)
redis.call('HEXPIRE', KEYS[1], ttl, 'FIELDS', 1, sid)
redis.call('HSET', KEYS[2], sid, roles)
redis.call('HEXPIRE', KEYS[2], ttl, 'FIELDS', 1, sid)
return 1
