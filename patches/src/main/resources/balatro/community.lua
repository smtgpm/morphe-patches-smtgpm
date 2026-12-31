-- Read only inert metadata here. Steamodded loads selected mods on the next launch.
MORPHE_COMMUNITY = {}
do
    local fs, c = love.filesystem, MORPHE_COMMUNITY
    local request = MORPHE_HAS_POKERMON and 'morphe-pokermon.enabled' or 'morphe-steam.enabled'
    local file = 'morphe-community.selection'
    local loading = 'morphe-pokermon.loading'
    local by_id, visible, keys = {}, {}, {}
    local saved = fs.read(file) or ''
    local pending = {}
    for key in saved:gmatch('[^\n]+') do pending[key] = true end
    c.mods = {}
    for folder, id, name, version, pin, needs in assert(fs.read('community.tsv')):gmatch(
        '([^\t\n]+)\t([^\t\n]+)\t([^\t\n]+)\t([^\t\n]*)\t([^\t\n]+)\t([^\t\n]*)') do
        local key = id .. ':' .. assert(pin:match('#(%x+)$'))
        local mod = {folder = folder, id = id, name = name, version = version, key = key, needs = needs}
        mod.selected, pending[key] = pending[key] == true, nil
        c.mods[#c.mods + 1], by_id[id] = mod, mod
    end

    local function enable(mod)
        mod.selected = true
        for id in mod.needs:gmatch('[^,]+') do
            if by_id[id] and not by_id[id].selected then enable(by_id[id]) end
        end
    end

    function c.change(mod)
        local old = {}
        for _, item in ipairs(c.mods) do old[item] = item.selected end
        if not mod then
            for _, item in ipairs(c.mods) do item.selected = false end
        elseif mod.selected then
            for _, item in ipairs(c.mods) do
                for id in item.needs:gmatch('[^,]+') do
                    if item.selected and id == mod.id then return 'Required by ' .. item.name end
                end
            end
            mod.selected = false
        else
            enable(mod)
        end
        local selected = {}
        for _, item in ipairs(c.mods) do
            if item.selected then selected[#selected + 1] = item.key .. '\n' end
        end
        local ok = fs.write(file, table.concat(selected))
        if ok then
            if #selected > 0 then ok = fs.write(request, '1')
            elseif not MORPHE_HAS_POKERMON and fs.getInfo(request) then ok = fs.remove(request) end
        end
        if not ok then
            for item, value in pairs(old) do item.selected = value end
            fs.write(file, saved)
            return 'Could not save changes'
        end
        saved = table.concat(selected)
        G.MORPHE_RELOAD = true
        return G.STAGE == G.STAGES.RUN and 'Pending until next launch' or 'Close the menu to reload'
    end

    -- A repatch can remove a dependency or replace it with a different revision.
    -- Do not silently run a subset of a saved selection or enable new code.
    local stale = next(pending) ~= nil
    for _, mod in ipairs(c.mods) do
        if mod.selected then
            for id in mod.needs:gmatch('[^,]+') do
                if by_id[id] and not by_id[id].selected then stale = true end
            end
        end
    end
    if stale or fs.getInfo(loading) then
        fs.remove(request)
        fs.remove(file)
        saved = ''
        for _, mod in ipairs(c.mods) do mod.selected = false end
        c.message = stale and 'Mods changed. Select them again.' or 'Startup failed. Community mods disabled.'
    elseif fs.getInfo(request) then
        for _, mod in ipairs(c.mods) do
            if mod.selected then
                visible[mod.folder] = true
                keys[#keys + 1] = mod.key
            end
        end
        table.sort(keys)
        local root = 'morphe-poke-profiles'
        if #keys > 0 then
            local signature = (MORPHE_HAS_POKERMON and 'poke:' or 'steam:') .. table.concat(keys, ',')
            local hash = love.data.hash('sha256', signature)
            root = 'morphe-community-' .. hash:gsub('.', function(b) return ('%02x'):format(b:byte()) end)
        end
        -- Workers read this snapshot, never the pending selection changed during a run.
        if (#keys == 0 and not MORPHE_HAS_POKERMON) or not fs.write('morphe-community.active', root) then
            fs.remove(request)
            c.message = 'Community profile unavailable'
        end
    end

    function c.filter(nfs)
        local list = nfs.getDirectoryItems
        function nfs.getDirectoryItems(path)
            local items = list(path)
            if path:gsub('/+$', '') == 'Mods' then
                for i = #items, 1, -1 do
                    if items[i]:match('^community_') and not visible[items[i]] then table.remove(items, i) end
                end
            end
            return items
        end
    end
end
