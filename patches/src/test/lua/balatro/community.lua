-- Test the community dispatcher without running third-party Lua.
local files, fail = {}, false
local fs = {
    read = function(k) return files[k] end,
    write = function(k, v) if fail then return false end; files[k] = v; return true end,
    remove = function(k) files[k] = nil; return true end,
    getInfo = function(k) return files[k] end
}
G = {STAGES = {RUN = 1}}
love = {filesystem = fs, data = {hash = function(_, text) return text end}}
local function row(id, needs)
    return table.concat({'community_' .. id, id, id, '1.0', 'org/' .. id .. '@123#abc', needs or ''}, '\t')
end
files['community.tsv'] = row('cards', 'lib') .. '\n' .. row('lib') .. '\n' .. row('other')
local active, request = 'morphe-community.active', 'morphe-steam.enabled'
local function launch()
    dofile('src/main/resources/balatro/community.lua')
    return MORPHE_COMMUNITY
end
local c = launch()
assert(#c.mods == 3 and not c.mods[1].selected and not files[request])
c.change(c.mods[1])
assert(c.mods[2].selected and not c.mods[3].selected and files[request])
assert(c.change(c.mods[2]) == 'Required by cards')
c = launch()
local first = assert(files[active])
local nfs = {getDirectoryItems = function() return {'Steamodded', 'community_cards', 'community_other', 'community_lib'} end}
c.filter(nfs)
assert(table.concat(nfs.getDirectoryItems('Mods/'), ',') == 'Steamodded,community_cards,community_lib')
assert(#nfs.getDirectoryItems('Mods/Steamodded') == 4)
fail = true
assert(c.change(c.mods[3]) == 'Could not save changes' and not c.mods[3].selected)
fail = false
c.change(c.mods[3])
assert(files[active] == first and #nfs.getDirectoryItems('Mods') == 3)
c = launch()
assert(files[active] ~= first)
c.change(c.mods[3])
c = launch()
assert(files[active] == first)
c.change()
assert(not files[request])
MORPHE_HAS_POKERMON = true
files['morphe-pokermon.enabled'] = '1'
c = launch()
assert(files[active] == 'morphe-poke-profiles')
c.change(c.mods[1])
c = launch()
assert(files[active] ~= first and files[active] ~= 'morphe-poke-profiles')
local original = files['community.tsv']
files['community.tsv'] = original:gsub('lib@123#abc', 'lib@123#def')
c = launch()
assert(c.message:find('changed') and not c.mods[1].selected and not files['morphe-pokermon.enabled'])
files['community.tsv'] = original
c = launch()
c.change(c.mods[1])
files['morphe-pokermon.loading'] = '1'
c = launch()
assert(c.message and not c.mods[1].selected and not files['morphe-community.selection'])
print('Community dependencies, rollback, profile isolation, discovery and startup recovery passed')

-- Run the Community panel with the catalog's actual tab/back callbacks.
local harness = dofile('src/test/lua/balatro/harness.lua')
love.filesystem = fs
files['morphe-pokermon.loading'] = nil
files['community.tsv'] = original .. '\n' .. row('a') .. '\n' .. row('b') .. '\n' .. row('c') .. '\n' .. row('d')
MORPHE_HAS_POKERMON = false
c = launch()
local function read(name)
    local f = assert(io.open('src/main/resources/balatro/' .. name))
    local code = f:read('*a')
    f:close()
    return code
end
local menu = read('community_menu.lua')
local catalog = read('mods.lua'):gsub('local categories = {', function() return menu .. '\nlocal categories = {' end)
assert((loadstring or load)(catalog))()
local function tap(target) G.FUNCS.morphe_community{UIBox = G.OVERLAY_MENU, config = {ref_table = target}} end
tap()
local panel = harness.detail()
assert(panel.nodes[2].ref_table.mod.id == 'cards')
assert(harness.back.config.button == 'morphe_mod_list')
tap(panel.nodes[2].ref_table)
assert(c.mods[1].selected and c.mods[2].selected)
panel = harness.detail()
local buttons = panel.nodes[#panel.nodes-1].nodes
assert(buttons[#buttons].label[1] == 'Next')
tap(buttons[#buttons].ref_table)
assert(harness.detail().nodes[2].ref_table.mod.id == 'd')
tap{clear = true}
assert(not c.mods[1].selected and not c.mods[2].selected)
G.FUNCS.morphe_mod_list()
assert(harness.back.config.id == 'overlay_menu_back_button')
print('Community panel, pagination and back navigation passed')
