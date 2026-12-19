## Integrated Storage

[![Build Status](https://github.com/CyclopsMC/IntegratedStorage/workflows/CI/badge.svg)](https://github.com/CyclopsMC/IntegratedStorage/actions?query=workflow%3ACI)
[![Coverage Status](https://coveralls.io/repos/github/CyclopsMC/IntegratedStorage/badge.svg)](https://coveralls.io/github/CyclopsMC/IntegratedStorage)
[![Download](https://img.shields.io/static/v1?label=Maven&message=GitHub%20Packages&color=blue)](https://github.com/CyclopsMC/packages/packages/)
[![Discord](https://img.shields.io/discord/386052815128100865.svg?colorB=7289DA&logo=data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAHYAAABWAgMAAABnZYq0AAAACVBMVEUAAB38%2FPz%2F%2F%2F%2Bm8P%2F9AAAAAXRSTlMAQObYZgAAAAFiS0dEAIgFHUgAAAAJcEhZcwAACxMAAAsTAQCanBgAAAAHdElNRQfhBxwQJhxy2iqrAAABoElEQVRIx7WWzdGEIAyGgcMeKMESrMJ6rILZCiiBg4eYKr%2Fd1ZAfgXFm98sJfAyGNwno3G9sLucgYGpQ4OGVRxQTREMDZjF7ILSWjoiHo1n%2BE03Aw8p7CNY5IhkYd%2F%2F6MtO3f8BNhR1QWnarCH4tr6myl0cWgUVNcfMcXACP1hKrGMt8wcAyxide7Ymcgqale7hN6846uJCkQxw6GG7h2MH4Czz3cLqD1zHu0VOXMfZjHLoYvsdd0Q7ZvsOkafJ1P4QXxrWFd14wMc60h8JKCbyQvImzlFjyGoZTKzohwWR2UzSONHhYXBQOaKKsySsahwGGDnb%2FiYPJw22sCqzirSULYy1qtHhXGbtgrM0oagBV4XiTJok3GoLoDNH8ooTmBm7ZMsbpFzi2bgPGoXWXME6XT%2BRJ4GLddxJ4PpQy7tmfoU2HPN6cKg%2BledKHBKlF8oNSt5w5g5o8eXhu1IOlpl5kGerDxIVT%2BztzKepulD8utXqpChamkzzuo7xYGk%2FkpSYuviLXun5bzdRf0Krejzqyz7Z3p0I1v2d6HmA07dofmS48njAiuMgAAAAASUVORK5CYII%3D)](https://discord.gg/9yDxubB)

Utilities for storing ingredients within Integrated Dynamics networks

### Features
* **Item Battery** and **Fluid Battery**: store many different types in one block. The capacity is shared by all types.
* Batteries keep their contents when broken, so they can be moved without emptying them.
* Placed next to a Logic Cable, a battery's contents become part of the network's storage, for Integrated Tunnels and Integrated Terminals. Each battery has a priority and a channel.
* Without a network, hoppers, pipes and machines can insert and extract on all sides, and comparators read the fill level.
* Upgrading: combine batteries of the same kind in a crafting grid, or let a placed battery absorb others through its GUI.
* Lock types, void overflow, and a filter slot that takes a variable card with an item or fluid predicate.
* Dedicated battery aspects for the Inventory Reader and Fluid Reader.
* Single battery items can be filled and emptied by machines and tanks, for example a Fluid Battery on a tank like a bucket.
* Placed batteries show their fill level and largest types in their windows.
* Creative batteries provide an infinite amount of the items or fluids they are configured with.
* With Integrated Mekanism installed, a Chemical Battery stores Mekanism chemicals.

### How it works
* **External stores:** a battery's contents are not saved in the block or item. Each battery refers to a store, which is saved in its own file in the world's `data/integratedstorage` folder. Instead of the contents, block entities and items hold the store id and a small summary for tooltips and rendering, so full batteries don't make chunks or item data large.
* **Push events:** batteries report every change through the storage change events of Common Capabilities. Integrated Dynamics networks use these to update their index, instead of scanning each battery for changes.
* **Upgrading:** combining or absorbing batteries adds up their capacities and merges their stores into one.
* Other mods can add battery kinds for their own ingredient types through the battery type API, as Integrated Mekanism does for chemicals.

All stable releases (including deobfuscated builds) can be found on [CurseForge](https://www.curseforge.com/minecraft/mc-mods/integrated-storage/files).

[Development builds](https://github.com/CyclopsMC/packages/packages/) are hosted as GitHub packages.

### Contributing
* Before submitting a pull request containing a new feature, please discuss this first with one of the lead developers.
* When fixing an accepted bug, make sure to declare this in the issue so that no duplicate fixes exist.
* All code must comply to our coding conventions, be clean and must be well documented.

### Issues
* All bug reports and other issues are appreciated. If the issue is a crash, please include the FULL Forge log.
* Before submission, first check for duplicates, including already closed issues since those can then be re-opened.

### Branching Strategy

For every major Minecraft version, a master-{mc_version} branch exists.

### License
All code and images are licenced under the [MIT License](LICENSE.txt)
