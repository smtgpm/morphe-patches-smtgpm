-- Read a trusted local build. Compile the two entry points and run only the boot dispatcher.
-- Mod entry points and the game itself are never executed here.
local apk = assert(zip.open(assert(arg[1], 'Pass a Steamodded Mod Loader APK')))
local function asset(path)
    local f = assert(apk:open('assets/' .. path), path)
    local data = f:read('*a')
    f:close()
    return data
end

local files = {['community.tsv'] = asset('community.tsv')}
local fs = {
    read = function(k) return files[k] end,
    write = function(k, v) files[k] = v; return true end,
    remove = function(k) files[k] = nil; return true end,
    getInfo = function(k) return files[k] end,
    load = function(k) return function() return k end end
}
local main = asset('main.lua')
assert(load(main, 'main'))
assert(load(asset('morphe-poke/main.lua'), 'Steamodded'))
local boot = main:sub(1, assert(main:find('if (jit.arch', 1, true)) - 1)
local function launch()
    local env = setmetatable({
        love = {filesystem = fs, data = {hash = function(_, text) return text end}},
        G = {STAGE = 1, STAGES = {RUN = 2}}
    }, {__index = _G})
    local target = assert(load(boot, 'boot', 't', env))()
    return env.MORPHE_COMMUNITY, target
end

local c, start = launch()
assert(not start and #c.mods > 0)
for i = 1, #c.mods do
    c.change(c.mods[i])
    c, start = launch()
    assert(start == 'morphe-poke/main.lua' and files['morphe-community.active'])
    local nfs = {getDirectoryItems = function()
        local items = {'Steamodded'}
        for _, mod in ipairs(c.mods) do items[#items + 1] = mod.folder end
        return items
    end}
    c.filter(nfs)
    local visible = {}
    for _, folder in ipairs(nfs.getDirectoryItems('Mods')) do visible[folder] = true end
    assert(visible.Steamodded and visible[c.mods[i].folder])
    for _, mod in ipairs(c.mods) do
        assert((visible[mod.folder] == true) == mod.selected)
        if mod.selected then
            for id in mod.needs:gmatch('[^,]+') do
                for _, other in ipairs(c.mods) do
                    if id == other.id then assert(visible[other.folder]) end
                end
            end
        end
    end
    -- Intentionally leave the startup marker as a crashed mod would.
    c, start = launch()
    assert(not start and c.message and not files['morphe-community.selection'])
    for _, mod in ipairs(c.mods) do assert(not mod.selected) end
end
print('Packaged entry points, dependency visibility and crash recovery passed for ' .. #c.mods .. ' mods')
