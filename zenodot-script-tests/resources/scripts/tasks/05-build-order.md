# Order of dependent modules

Each entry in modules names a module and, after the colon, the modules it depends on, separated by commas (there may be none). Find the order in which to build them so that every module comes after all of its dependencies. Whenever several modules could be built next, take the one that is first in alphabetical order. A module that is only mentioned as a dependency counts as a module without dependencies. If a circular dependency makes a complete order impossible, return a list with the single entry "CYCLE".

**Result:** List<String>: module names in build order, or ["CYCLE"]
