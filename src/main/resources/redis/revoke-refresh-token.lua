-- Both hashes are scoped to a single user. Never enumerate the entire keyspace.
local action, argument = unpack(ARGV)
if action == 'stale' then
    -- Drop only the access projection. Valid refresh tokens can load the new roles.
    for _, sid in ipairs(redis.call('HKEYS', KEYS[2])) do
        if redis.call('HGET', KEYS[2], sid) ~= argument then
            redis.call('HDEL', KEYS[2], sid)
        end
    end
    return 1
end
local sid = argument
if action == 'all' then
    return redis.call('DEL', KEYS[1], KEYS[2])
end
for _, key in ipairs(KEYS) do
    if action == 'one' then
        redis.call('HDEL', key, sid)
    elseif action == 'others' then
        for _, field in ipairs(redis.call('HKEYS', key)) do
            if field ~= sid then
                redis.call('HDEL', key, field)
            end
        end
    end
end
return 1
