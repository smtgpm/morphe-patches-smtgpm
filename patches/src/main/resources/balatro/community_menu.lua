-- Use the same tab and Back behavior as the built-in catalog.
local function community_button()
    return UIBox_button{label = {'Community'}, col = true, scale = 0.31, minw = 2.45, minh = 0.6,
        button = 'morphe_community', colour = G.C.BLUE}
end

do
    local c = MORPHE_COMMUNITY
    local function panel(first)
        local nodes = {line('Community Mods', 0.5)}
        if MORPHE_HAS_POKERMON then
            nodes[#nodes + 1] = line('Community mods run alongside Pokermon.', 0.32)
        end
        local last = math.min(first + 5, #c.mods)
        for i = first, last do
            local mod = c.mods[i]
            local loaded = SMODS and SMODS.Mods and SMODS.Mods[mod.id]
            local status = mod.selected and 'On' or 'Off'
            if mod.selected and not G.MORPHE_RELOAD then
                status = loaded and loaded.can_load and 'Active' or 'Inactive'
            end
            nodes[#nodes + 1] = UIBox_button{
                label = {mod.name .. '  ' .. mod.version .. '  /  ' .. status},
                button = 'morphe_community', ref_table = {mod = mod, first = first},
                colour = mod.selected and G.C.GREEN or G.C.BLUE, minw = 10, minh = 0.55, scale = 0.36
            }
        end
        local row = {n = G.UIT.R, config = {align = 'cm', padding = 0.08}, nodes = {}}
        local function button(label, target, action)
            row.nodes[#row.nodes + 1] = UIBox_button{label = {label}, col = true, minw = 2.5, minh = 0.6,
                button = action or 'morphe_community', ref_table = target, scale = 0.32}
        end
        if first > 1 then button('Previous', {first = first - 6}) end
        button('Disable all', {clear = true})
        if MORPHE_POKE_ACTIVE then button('Steamodded', nil, 'mods_button') end
        if last < #c.mods then button('Next', {first = last + 1}) end
        nodes[#nodes + 1] = row
        nodes[#nodes + 1] = line(c.message or 'Tap a mod to toggle it. Each combination has separate saves.', 0.3)
        return page(nodes)
    end
    G.FUNCS.morphe_community = function(e)
        local args = e.config.ref_table or {}
        if args.mod or args.clear then c.message = c.change(args.mod) end
        show(panel, args.first or 1)
        set_back('morphe_mod_list')
    end
end
