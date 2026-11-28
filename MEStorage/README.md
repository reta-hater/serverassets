# MEStorage

AE2-style network storage for Paper (26.3). Everything uses vanilla blocks, so no resource pack is needed
and Bedrock players joining through Geyser can use it too.

## Build

    ./gradlew build        (Windows: gradlew.bat build)

The jar is `build/libs/MEStorage-1.0.0.jar`. Drop it into `plugins/`.
Requires Java 25 to run (Gradle downloads a JDK 25 for the build if needed).

## Blocks

| Item           | Looks like                     | What it does                                                    |
|----------------|--------------------------------|-----------------------------------------------------------------|
| ME Cable       | Iron bars                      | Connects network blocks. Blocks touching each other also connect |
| ME Drive       | Chiseled polished blackstone   | Right-click: holds up to 9 storage cells                         |
| ME Terminal    | Cartography table              | Right-click: browse, search, insert and take items               |
| ME Import Bus  | Raw copper block               | Pulls items from touching chests/barrels/hoppers/shulkers/furnace output into the network |
| ME Export Bus  | Raw iron block                 | Pushes items from the network into touching chests/barrels/etc., only items in its filter |

Everything that touches (cables, drives, terminals, buses) joins the same network.
Sneak + hold a block to place blocks against network blocks instead of opening them.

## Storage cells

1K / 4K / 16K / 64K / 256K cells (capacity in config.yml). A cell holds up to 63 item types.
The contents are stored inside the cell item, so you can take a cell out of a drive and carry it.
Cells cannot be stored inside other cells.

## Terminal

* Left-click an item: take a stack. Right-click: take half. Shift-click: straight into your inventory.
* Click with an item on your cursor (or shift-click one in your inventory): store it. Right-click stores one.
* Bottom row: previous/next page, sort (amount/name), search (type in chat), clear search.

## Bus filter

Right-click a bus to open its filter (9 ghost slots).
Tap an empty slot to pick an item from your inventory (or click it with an item on your cursor). Tap a filled slot to remove it.
Import bus: empty filter = import everything. Export bus: needs at least one filter item.

## Autocrafting

* **Blank pattern** (paper): encode it at an **ME Pattern Encoder** (fletching table). Tap an empty slot to pick an item from
  your inventory, tap a filled slot to change its amount (processing patterns) or remove it, then Encode. It uses one blank
  pattern from your inventory. Everything works with plain taps, so Bedrock (Geyser) players can use it; Java players can
  also click a slot with an item on their cursor.
  Bedrock players (detected by their Floodgate UUID) get a labelled strip instead of the 3x3 picture: every slot's name says
  what it is ("Grid Top-left: Iron Ingot", "Output 2: empty"), so it still makes sense if their client draws slots in a
  different arrangement. `encoder-layout` in `config.yml` can force `grid` or `linear` for everyone.
  * *Crafting* patterns: a 3x3 recipe, done virtually by the network.
  * *Processing* patterns: inputs and outputs (with amounts) for a machine.
* **ME Pattern Provider** (chiseled quartz block): holds 9 patterns. Processing patterns push their inputs into
  containers touching the provider. Furnaces touching a provider also hand their finished items back to the network.
  A furnace pattern can have a second input for fuel (e.g. 8 iron ore + 1 coal -> 8 iron ingots). Any item the server
  treats as furnace fuel works (coal, wood, carpets, dried kelp blocks, lava buckets...). The item with a smelting
  recipe goes in the input slot and the fuel in the fuel slot, whatever order you encoded them in. If the furnace already
  holds a different fuel, the pattern's fuel is skipped until that one has burnt, so mixed fuels never get stuck.
  Empty buckets left by lava are returned to the network. Leftover fuel stays in the furnace.
  For other machines use an import bus to bring results back.
* In the terminal, click **View** to switch to craftable items, click an item, pick an amount and press Start.
  Missing ingredients are listed. The clock button shows running jobs, and clicking a job cancels it.
* Ingredients are taken from storage just before each craft, so cancelling never loses items. Jobs are not saved
  across restarts; items already pushed into a machine still come back through your import bus or provider.

## Processing subnets

A subnet extends a pattern provider's reach, so machines (like furnaces) can be far from the provider.

* **ME Processing Cable** (glass pane) links subnet blocks. **ME Processing Port** (composter) exposes every container
  touching it to the provider.
* Run processing cables from a pattern provider to the machines and put a port touching each machine. The provider can then
  push ingredients into any of them, and furnaces on the subnet hand their results back automatically.
* A subnet is separate from your storage network: only providers that touch it connect to it, and the storage network never
  spreads into it. Several providers can share one subnet.
* Crafts are handed out round robin: each craft goes to the next connected machine in turn (skipping any that is full), so
  several furnaces work in parallel. Cooking patterns (anything a furnace, blast furnace or smoker makes) only go to a furnace type that can make it;
  other processing patterns go to plain containers (chests, barrels, hoppers...), never into furnaces.
* If several pattern providers hold the same pattern they share the work: crafts go round robin over the machines of all of
  them. A provider that is busy with a different craft is skipped unless every provider holding the pattern is busy.
* Machines must be in loaded chunks to be used.
* Ports are composters. Right-clicking one doesn't compost anything, but a hopper pointing into a port would fill it with
  compostable items, so keep hoppers from feeding into ports.

## Recipes

All recipes use vanilla ingredients only (I = iron ingot, Q = quartz, R = redstone, G = glass pane):

* Cable (x4, shapeless): lightning rod + redstone + quartz
* Drive:        IQI / RBR / IQI   (B = chiseled polished blackstone)
* Terminal:     IGI / QCQ / IRI   (C = cartography table)
* Import bus:   ICI / QHQ / IRI   (C = copper ingot, H = hopper)
* Export bus:   ICI / QDQ / IRI   (C = copper ingot, D = dropper)
* Blank pattern (x2, shapeless): paper + quartz + redstone
* Processing cable (x4, shapeless): glass pane + copper ingot + redstone
* Processing port:  ICI / QBQ / IRI   (C = copper ingot, B = composter)
* Pattern provider: IPI / QBQ / IRI   (P = paper, B = chiseled quartz block)
* Pattern encoder:  IPI / QFQ / IRI   (F = fletching table)
* Cells:        GQG / QRQ / XXX   X = iron (1K), gold (4K), diamond (16K), emerald (64K), netherite (256K)

Custom items can't be used as ingredients in other recipes.

## Commands

`/mestorage help` (alias `/mes help`) gives you a written guide book covering everything in this README.

`/mestorage slots [9|27|54]` (admin) opens a test screen where every slot is numbered and each row has its own colour. Open it
as a Java player and as a Bedrock player to compare how the two clients lay out container slots.

`/mestorage give <player> <item> [amount]` (alias `/mes`, permission `mestorage.admin`).
Items: cable, drive, terminal, import_bus, export_bus, processing_cable, processing_port, pattern, pattern_provider, encoder, cell_1k, cell_4k, cell_16k, cell_64k, cell_256k.
`mestorage.use` (default: everyone) allows using network blocks.

## Notes

* Network layout and drive contents are saved to `plugins/MEStorage/network.yml` every 30 seconds and on shutdown.
* Network blocks are protected from explosions, pistons, endermen and the wither. Breaking one with a tool gives the item back; cells inside a drive drop too.
* Not included (yet): power/channels, wireless terminals, storage buses.
