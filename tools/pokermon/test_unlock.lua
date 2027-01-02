-- Run with texlua against a trusted local Pokermon build.
local apk = assert(zip.open(assert(arg[1], 'Pass a Pokermon APK')))
local file = assert(apk:open('assets/Mods/Steamodded/src/card_draw.lua'))
local source = file:read('*a'):gsub('\r\n', '\n')
file:close()
apk:close()

-- Run the packaged draw steps. Android picks the last colliding target.
local hits = {}
local function register(node) hits[#hits + 1] = node end
local env = {pairs = pairs, add_to_drawhash = register, SMODS = {draw_ignore_keys = {}}}
local function step(key)
    local body = assert(source:match("SMODS.DrawStep {\n    key = '" .. key .. "',(.-)\n}"), key)
    return assert(load('return {' .. body .. '}', key, 't', env))()
end
local children, finish = step('others'), step('drawhash_boundingrect')
assert(children.order < finish.order)
local unlock = {draw = register}
local other = {draw = register}
local card = {children = {morphe_unlock = unlock, other = other}, draw_boundingrect = function() end}
children.func(card)
finish.func(card)
assert(#hits == 3 and hits[1] == other and hits[2] == card and hits[3] == unlock,
    'Unlock must register once after the card, ahead of it in touch priority')
hits = {}
card.children.morphe_unlock = nil
children.func(card)
finish.func(card)
assert(#hits == 2 and hits[1] == other and hits[2] == card)
print('Pokermon collection Unlock touch priority passed')
