# Choose the most valuable load

Each entry in parcels consists of a name, a weight in kg and a value in EUR, both whole numbers. Choose the parcels for my van so that their total weight is at most maxWeight and their total value is as high as possible. Each parcel can be taken only once. If several selections have the same highest value, take the one with the lower total weight; if there is still a tie, the one with fewer parcels; and after that the one whose alphabetically sorted list of names comes first when compared name by name. Return the chosen names in alphabetical order together with the total weight and the total value.

**Result:** Map<String, Object> with "names" -> List<String>, "weight" -> Integer and "value" -> Integer
