# Stepper

A Fabric mod for Minecraft 26.4 that gives every building block in the game, from vanilla and from every other mod you have installed, a full set of shapes:

- **Stairs** and **slabs**, for blocks that don't already have them
- **Vertical slabs** and **vertical stairs** for every building block
- **Small stairs** and **vertical small stairs** for every building block

It also changes how slabs combine: **any two slabs can share a block**, and two slabs of the same kind no longer merge into a full block.

## The shapes

- **Stairs and slabs** behave exactly like vanilla ones. Stepper only fills the gaps: if a block already has stairs or a slab (vanilla or from another mod), that one is kept and Stepper doesn't add a second.
- **Vertical slab:** half a block standing against one side. It goes against the side nearest to where you click, with a plain right-click. It can be waterlogged.
- **Vertical stairs:** a full-size stair turned on its side, standing full height in one corner of the block. It goes in the corner nearest to where you click, the same as the vertical small stair below. It can be waterlogged.
- **Small stair:** two steps, each 1/3 of a block tall, so the whole piece is 2/3 of a block tall. It places, rotates, forms corners and flips upside down like vanilla stairs, and it can be waterlogged.
- **Vertical small stair:** the same two steps turned on their side, standing full height in one corner of the block. It goes in the corner nearest to where you click: click the left or right half of a wall and it hugs that wall on that side, or click the top of a block and it goes in the quarter you clicked.

## Mixing slabs

- Place any slab into the empty half of another slab and both stay: a stone bottom with an oak top, glass over brick, a modded slab on a vanilla one. This works for vanilla, modded and Stepper slabs.
- Two slabs of the same kind also stay two separate halves instead of turning into a full block.
- Vertical slabs mix too: place a vertical slab against the open face of another vertical slab and the two share the block side by side (north and south, or west and east). Any two Stepper vertical slabs work, including two of the same kind.
- Mine the half you're looking at and only that half breaks and drops. The other half stays where it is. Each half needs its own tool to drop, like vanilla (a stone half needs a pickaxe).
- Pick block (middle-click) gives you the half you're looking at.

## Which blocks count

At startup Stepper finds every plain, full-cube building block: stone, planks, bricks, wool, ores, terracotta, glass and stained glass, modded bricks and so on. It skips chests and machines, leaves, slime and honey, odd shapes and unbreakable blocks.

## How it looks and behaves

- **Looks like the base block.** Models are cut from the base block's own model while the world renders, so textures, resource packs, random texture variants, overlays and biome tints (like grass) all carry over. Glass shapes stay see-through.
- **Behaves like the base block.** Same sound, map color, hardness, blast resistance and light level. Each shape mines at the base block's speed and only drops when you use a tool that could harvest the base block.
- **Names** come from the base block: "End Stone Stairs", "Glass Slab", "Vertical Stone Slab", "Vertical Stone Stairs", "Small Oak Planks Stairs".

## Recipes

| Shape | Crafting | Stonecutter (1 base block) |
|---|---|---|
| Stairs | 6 base blocks in a stair shape make 4 | 1 |
| Slab | 3 base blocks in a row make 6 (not when that already makes something else, like straw beds or snow) | 2 |
| Vertical slab | 1 slab makes 1 vertical slab, and back | 2 |
| Vertical stairs | 1 stair makes 1 vertical stair, and back | 1 |
| Small stairs | 3 base blocks in an L shape make 6 | 2 |
| Vertical small stairs | 1 small stair makes 1 vertical small stair, and back | 2 |

The vertical slab and vertical stairs recipes use whichever slab or stairs the block has, vanilla, modded or Stepper's.

Recipes are generated as a datapack in the world's `datapacks/stepper_generated` folder when the world or server starts, and it's enabled automatically. It's only rewritten when your list of block mods changes.

Everything is in the "Stepper" creative tab, grouped by base block.

## Multiplayer

Install it on the server and every client. Because the list of shapes depends on which block mods are installed, **the server and all players need the same block mods**, or players can't join. A shared modpack (PackWiz, Modrinth, CurseForge) takes care of that.

## Known limitations

- Pistons can't push a block holding two mixed slabs.
- A few modded blocks whose models are drawn by special code may show as full blocks in the inventory. Placed, they look right.
- Shapes made from flammable blocks (planks, wool) don't burn yet.

## Building

```
gradlew build
```
The jar is in `build/libs`.

`gradlew runSelftestServer` checks registration, shapes, placement, slab mixing, saving and half breaking, and `gradlew runSelftestClient` also takes screenshots of every shape.

## Credits

The small stair shape matches [Small Stairs](https://modrinth.com/mod/small-stairs119) by pitan76 (MIT), which is based on Sayo's original SmallStairs mod. Stepper is a separate implementation that generates shapes for every block instead of a fixed list.

## License

MIT
