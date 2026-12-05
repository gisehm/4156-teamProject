"""Builds src/main/resources/data/ingredient_nutrients.json.

The recipe catalog lists ingredient names without amounts, so the service
estimates a recipe's nutrition from a standard per-serving portion of each
ingredient. This script maps every catalog ingredient name to one food in
the USDA FoodData Central "SR Legacy" dataset and a portion size, and saves
the per-100 g values the service needs.

Usage (from the MealPlanningService folder):
  1. Download the SR Legacy JSON from
     https://fdc.nal.usda.gov/download-datasets and unzip it.
  2. python3 scripts/build_ingredient_nutrients.py <path to SR Legacy JSON>

Each rule below is (ingredient pattern, USDA description, portion group).
Rules are tried in order and the first match wins, so specific patterns
come before general ones. The USDA description must match the start of one
food description exactly.
"""

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RECIPES = ROOT / "src/main/resources/data/food_recipes.json"
OUTPUT = ROOT / "src/main/resources/data/ingredient_nutrients.json"

# Grams of an ingredient in one serving, by kind of ingredient.
PORTIONS = {
    "none": 0,        # water, leavening, colours: nothing meaningful
    "pinch": 1,       # salt, ground spices, tempering seeds, dried herbs
    "herb": 5,        # fresh herbs, garlic, ginger, chillies, lemon juice
    "condiment": 10,  # sauces, vinegars, pastes, sweeteners, extracts
    "fat": 10,        # oils, butter, ghee (about 2 teaspoons)
    "nut": 15,        # nuts, seeds and dried fruit eaten as part of a dish
    "cheese": 25,     # hard and soft cheeses, cream
    "aromatic": 40,   # onion, tomato and similar base vegetables
    "legume": 40,     # dry lentils, beans and dals
    "grain": 50,      # dry rice, flour, pasta, oats, bread
    "dairy": 100,     # milk, yogurt and other liquids used as a base
    "vegetable": 75,  # main vegetables
    "fruit": 75,      # fruit
    "egg": 50,        # one egg
    "protein": 100,   # meat, fish, paneer, tofu
}

RULES = [
    # Zero-energy or non-food items.
    (r"\b(water|ice cubes|soda water|aerated water|coal|charcoal|banana leaf"
     r"|silver foil|food colou?r|rose water|rose essence|rum|tea leaves"
     r"|rose petals|kewra|essence|agar agar|red wine|white wine|tea bags?"
     r"|toothpicks|gond|edible gum)\b",
     "Beverages, water, tap, drinking", "none"),
    (r"\b(eno|fruit salt)\b", "Salt, table", "none"),
    (r"\b(baking soda|cooking soda)\b", "Leavening agents, baking soda",
     "none"),
    (r"\bsalt\b", "Salt, table", "pinch"),
    (r"\bbaking powder\b", "Leavening agents, baking powder, double-acting,"
     " sodium aluminum sulfate", "none"),

    # Fats and oils.
    (r"\bolive oil\b", "Oil, olive, salad or cooking", "fat"),
    (r"\bsunflower oil\b", "Oil, sunflower, linoleic", "fat"),
    (r"\b(sesame|gingelly) oil\b", "Oil, sesame, salad or cooking", "fat"),
    (r"\bmustard oil\b", "Oil, mustard", "fat"),
    (r"\bcoconut oil\b", "Oil, coconut", "fat"),
    (r"\b(peanut|groundnut) oil\b", "Oil, peanut, salad or cooking", "fat"),
    (r"\b(canola|rice bran|vegetable|refined)? ?oil\b", "Oil, canola", "fat"),
    (r"\bghee\b", "Butter oil, anhydrous", "fat"),
    (r"\bsalted butter\b", "Butter, salted", "fat"),
    (r"\bbutter\b(?!milk)", "Butter, without salt", "fat"),
    (r"\b(nutralite|spread)\b(?!.*(nutella|cheese))",
     "Margarine, regular, 80% fat, composite, stick, without salt", "fat"),
    (r"\bmayo(nnaise)?\b", "Salad dressing, mayonnaise, regular", "condiment"),

    # Dairy.
    (r"\bcondensed milk\b",
     "Milk, canned, condensed, sweetened", "condiment"),
    (r"\bmilk powder\b", "Milk, dry, whole, without added vitamin D", "nut"),
    (r"\bbuttermilk\b",
     "Milk, buttermilk, fluid, cultured, lowfat", "dairy"),
    (r"\bcoconut milk\b", "Nuts, coconut milk, raw (liquid expressed from"
     " grated meat and water)", "cheese"),
    (r"\bcoconut water\b", "Nuts, coconut water (liquid from coconuts)",
     "dairy"),
    (r"\bsoy milk\b", "Soymilk, original and vanilla, unfortified", "dairy"),
    (r"\bmilk\b(?!.*chocolate)", "Milk, whole, 3.25% milkfat, with added"
     " vitamin D", "dairy"),
    (r"\b(cream cheese|mascarpone)\b", "Cheese, cream", "cheese"),
    (r"\bcheese spread\b",
     "Cheese spread, pasteurized process, American", "cheese"),
    (r"\b(cream|whipping)\b(?!.*(biscuit|ice))", "Cream, fluid, heavy"
     " whipping", "cheese"),
    (r"\b(curd|yogurt|yoghurt|dahi|tzatziki)\b",
     "Yogurt, plain, whole milk", "dairy"),
    (r"\b(paneer|chenna|cottage cheese)\b",
     "Cheese, mozzarella, whole milk", "protein"),
    (r"\bkhoa\b", "Milk, dry, whole, without added vitamin D", "nut"),
    (r"\bparmesan\b", "Cheese, parmesan, grated", "cheese"),
    (r"\bmozzarella\b", "Cheese, mozzarella, whole milk", "cheese"),
    (r"\bfeta\b", "Cheese, feta", "cheese"),
    (r"\bricotta\b", "Cheese, ricotta, whole milk", "cheese"),
    (r"\bgoat cheese\b", "Cheese, goat, soft type", "cheese"),
    (r"\b(cheese|cheezza)\b", "Cheese, cheddar", "cheese"),
    (r"\bice cream\b", "Ice creams, vanilla", "dairy"),
    (r"\bvanilla custard\b", "Puddings, vanilla, ready-to-eat", "dairy"),

    # Eggs, meat, fish, soy.
    (r"\begg whites?\b", "Egg, white, raw, fresh", "egg"),
    (r"\begg yolks?\b", "Egg, yolk, raw, fresh", "egg"),
    (r"\beggs?\b(?!plant|less| noodles)", "Egg, whole, raw, fresh", "egg"),
    (r"\bchicken stock\b", "Soup, stock, chicken, home-prepared", "dairy"),
    (r"\bchicken (thighs?|drumsticks?|legs?)\b", "Chicken, broilers or"
     " fryers, dark meat, thigh, meat only, raw", "protein"),
    (r"\bchicken\b", "Chicken, broiler or fryers, breast, skinless,"
     " boneless, meat only, raw",
     "protein"),
    (r"\b(mutton|lamb|goat meat)\b", "Game meat, goat, raw", "protein"),
    (r"\bbacon\b", "Pork, cured, bacon, unprepared", "protein"),
    (r"\b(prawns?|shrimps?)\b", "Crustaceans, shrimp, raw", "protein"),
    (r"\b(fish|basa|pomfret|hilsa|sardine|salmon|tuna|seer|surmai)\b",
     "Fish, tilapia, raw", "protein"),
    (r"\btofu\b", "Tofu, raw, firm, prepared with calcium sulfate",
     "protein"),
    (r"\bsoy (chunks|granules|nuggets)\b", "Soy flour, defatted", "legume"),

    # Legumes and dals.
    (r"\b(sprouts|sprouted)\b", "Mung beans, mature seeds, sprouted, raw",
     "vegetable"),
    (r"\b(black gram|urad)\b", "Mungo beans, mature seeds, raw", "legume"),
    (r"\b(bengal gram|chana|chickpeas?|kabuli|garbanzo|roasted gram|sattu"
     r"|hummus)\b", "Chickpeas (garbanzo beans, bengal gram), mature seeds,"
     " raw", "legume"),
    (r"\b(pigeon pea|toor|arhar|yellow lentil)\b",
     "Pigeon peas (red gram), mature seeds, raw", "legume"),
    (r"\b(moong|mung)\b", "Mung beans, mature seeds, raw", "legume"),
    (r"\b(kidney beans|rajma)\b",
     "Beans, kidney, all types, mature seeds, raw", "legume"),
    (r"\b(black eyed|lobia|cowpea)\b", "Cowpeas, common (blackeyes,"
     " crowder, southern), mature seeds, raw", "legume"),
    (r"\bblack beans\b", "Beans, black, mature seeds, raw", "legume"),
    (r"\bbaked beans\b", "Beans, baked, canned, plain or vegetarian",
     "vegetable"),
    (r"\b(lentils?|masoor|horse gram|kollu|moth|matki|dal|badi|wadi)\b",
     "Lentils, raw", "legume"),
    (r"\b(green peas|peas|lilva|avarekai|broad beans)\b",
     "Peas, green, raw", "vegetable"),

    # Nuts, seeds, dried fruit, sweeteners.
    (r"\bpeanut butter\b", "Peanut butter, smooth style, without salt",
     "nut"),
    (r"\broasted peanuts\b",
     "Peanuts, all types, dry-roasted, without salt", "nut"),
    (r"\b(peanuts?|groundnuts?)\b", "Peanuts, all types, raw", "nut"),
    (r"\bcashews?\b", "Nuts, cashew nuts, raw", "nut"),
    (r"\balmonds?\b", "Nuts, almonds", "nut"),
    (r"\bpistachios?\b", "Nuts, pistachio nuts, raw", "nut"),
    (r"\bwalnuts?\b", "Nuts, walnuts, english", "nut"),
    (r"\bpecans?\b", "Nuts, pecans", "nut"),
    (r"\bpine nuts\b", "Nuts, pine nuts, dried", "nut"),
    (r"\b(mixed nuts|dry fruits|mixed dry fruits|chironji)\b",
     "Nuts, mixed nuts, dry roasted, with peanuts, without salt added", "nut"),
    (r"\btahini\b", "Seeds, sesame butter, tahini, from roasted and toasted"
     " kernels (most common type)", "condiment"),
    (r"\bsesame\b", "Seeds, sesame seeds, whole, dried", "nut"),
    (r"\bflax\b", "Seeds, flaxseed", "nut"),
    (r"\bchia\b", "Seeds, chia seeds, dried", "nut"),
    (r"\b(pumpkin seeds|melon seeds)\b",
     "Seeds, pumpkin and squash seed kernels, dried", "nut"),
    (r"\bsunflower seeds\b", "Seeds, sunflower seed kernels, dried", "nut"),
    (r"\b(makhana|lotus seeds)\b", "Seeds, lotus seeds, dried", "nut"),
    (r"\bpoppy seeds|khuskhus\b", "Spices, poppy seed", "pinch"),
    (r"\b(raisins?|sultanas?)\b", "Raisins, dark, seedless", "nut"),
    (r"\bdates?\b(?! syrup)", "Dates, medjool", "nut"),
    (r"\bdried figs?\b", "Figs, dried, uncooked", "nut"),
    (r"\bprunes?\b", "Plums, dried (prunes), uncooked", "nut"),
    (r"\bcranberr", "Cranberries, dried, sweetened", "nut"),
    (r"\b(desiccated|dessicated|dry|dried) coconut|kopra|copra\b",
     "Nuts, coconut meat, dried (desiccated), not sweetened", "nut"),
    (r"\bcoconut\b(?! sugar)", "Nuts, coconut meat, raw", "nut"),
    (r"\bhoney\b", "Honey", "condiment"),
    (r"\b(maple syrup|date syrup)\b", "Syrups, maple", "condiment"),
    (r"\bjam\b", "Jams and preserves", "condiment"),
    (r"\bgulkand\b", "Jams and preserves", "condiment"),
    (r"\b(icing|caster|castor|confectioners|powdered) sugar\b",
     "Sugars, powdered", "condiment"),
    (r"\b(brown sugar|jaggery|gur|palm sugar|coconut sugar|cane sugar"
     r"|demerara)\b", "Sugars, brown", "condiment"),
    (r"\bsugar\b", "Sugars, granulated", "condiment"),
    (r"\bnutella\b", "Chocolate-flavored hazelnut spread", "condiment"),
    (r"\bcocoa\b", "Cocoa, dry powder, unsweetened", "condiment"),
    (r"\bwhite chocolate\b", "Candies, white chocolate", "nut"),
    (r"\bmilk chocolate\b", "Candies, milk chocolate", "nut"),
    (r"\bchocolate\b",
     "Chocolate, dark, 70-85% cacao solids", "nut"),
    (r"\bvanilla\b(?! (ice|custard))", "Vanilla extract", "none"),
    (r"\bgelatin\b", "Gelatins, dry powder, unsweetened", "condiment"),
    (r"\b(instant coffee|coffee)\b",
     "Beverages, coffee, instant, regular, powder", "pinch"),

    # Condiments and sauces.
    (r"\b(ketchup|tomato sauce)\b", "Catsup", "condiment"),
    (r"\bsoy sauce\b", "Soy sauce made from soy (tamari)", "condiment"),
    (r"\bbalsamic\b", "Vinegar, balsamic", "condiment"),
    (r"\b(apple cider|cider) vinegar\b", "Vinegar, cider", "condiment"),
    (r"\bvinegar|vinaigrette\b", "Vinegar, distilled", "condiment"),
    (r"\bmustard\b(?! (seeds?|oil|powder))", "Mustard, prepared, yellow",
     "condiment"),
    (r"\btamarind|kokum\b", "Tamarinds, raw", "condiment"),
    (r"\blemon juice|lime juice\b", "Lemon juice, raw", "herb"),
    (r"\b(lemon|lime|orange) (zest|rind|peel)\b", "Lemon peel, raw",
     "pinch"),

    # Spices and dried herbs.
    (r"\bturmeric\b", "Spices, turmeric, ground", "pinch"),
    (r"\b(dry ginger|ginger powder|saunth)\b", "Spices, ginger, ground",
     "pinch"),
    (r"\b(red chilli powder|chilli powder|chili powder|kashmiri red chilli"
     r" powder)\b", "Spices, chili powder", "pinch"),
    (r"\bpaprika\b", "Spices, paprika", "pinch"),
    (r"\b(cayenne|chilli flakes|chili flakes|dry red chill|dried red chill"
     r"|dried chill|kashmiri dry red chill|byadagi|guntur|red chilli\b)",
     "Spices, pepper, red or cayenne", "pinch"),
    (r"\bwhite pepper\b", "Spices, pepper, white", "pinch"),
    (r"\b(black pepper|peppercorns?|pepper corns?|sichuan)\b",
     "Spices, pepper, black", "pinch"),
    (r"\bcumin|jeera\b", "Spices, cumin seed", "pinch"),
    (r"\bcoriander (powder|seeds?)\b", "Spices, coriander seed", "pinch"),
    (r"\bmustard (seeds?|powder)\b", "Spices, mustard seed, ground", "pinch"),
    (r"\bfennel|saunf\b", "Spices, fennel seed", "pinch"),
    (r"\bfenugreek seeds?|methi seeds?|methi powder|fenugreek powder\b",
     "Spices, fenugreek seed", "pinch"),
    (r"\b(cinnamon|dalchini)\b", "Spices, cinnamon, ground", "pinch"),
    (r"\bcloves?\b(?! of garlic)", "Spices, cloves, ground", "pinch"),
    (r"\b(cardamom|elaichi)\b", "Spices, cardamom", "pinch"),
    (r"\bnutmeg\b", "Spices, nutmeg, ground", "pinch"),
    (r"\bmace|javitri\b", "Spices, mace, ground", "pinch"),
    (r"\bsaffron|kesar\b", "Spices, saffron", "pinch"),
    (r"\bstar anise|anise\b", "Spices, anise seed", "pinch"),
    (r"\b(carom|ajwain|kalonji|nigella|kala jeera)\b",
     "Spices, caraway seed", "pinch"),
    (r"\bbay lea", "Spices, bay leaf", "pinch"),
    (r"\b(dried )?oregano\b", "Spices, oregano, dried", "pinch"),
    (r"\b(dried )?thyme\b", "Spices, thyme, dried", "pinch"),
    (r"\b(dried basil|dry basil)\b", "Spices, basil, dried", "pinch"),
    (r"\b(dried fenugreek|kasuri methi)\b", "Spices, fenugreek seed",
     "pinch"),
    (r"\b(garlic powder)\b", "Spices, garlic powder", "pinch"),
    (r"\b(onion powder)\b", "Spices, onion powder", "pinch"),
    (r"\b(masala|curry powder|sambar powder|rasam powder|seasoning"
     r"|mixed herbs|mix herbs|asafoetida|hing|amchur|mango powder"
     r"|anardana|za'atar|stone flower|garam|sumac|tarragon|spirulina"
     r"|bath powder|podi|powder)\b",
     "Spices, curry powder", "pinch"),
    (r"\bcurry leaves|kaffir lime|lemongrass|lemon grass|galangal\b",
     "Spices, bay leaf", "pinch"),

    # Fresh herbs and aromatics.
    (r"\b(coriander|cilantro)\b", "Coriander (cilantro) leaves, raw",
     "herb"),
    (r"\bmint\b", "Spearmint, fresh", "herb"),
    (r"\bparsley\b", "Parsley, fresh", "herb"),
    (r"\bdill\b", "Dill weed, fresh", "herb"),
    (r"\b(basil|tulsi)\b", "Basil, fresh", "herb"),
    (r"\brosemary\b", "Rosemary, fresh", "herb"),
    (r"\b(chives|spring onion greens|fresh herbs|sage)\b", "Chives, raw",
     "herb"),
    (r"\bgarlic\b", "Garlic, raw", "herb"),
    (r"\bginger\b", "Ginger root, raw", "herb"),
    (r"\bfresh turmeric\b", "Ginger root, raw", "herb"),
    (r"\b(green chill|green chili|jalapeno|thai red chilli|birds eye"
     r"|fresh red chill|chilli paste)",
     "Peppers, hot chili, green, raw", "herb"),

    # Vegetables.
    (r"\b(spring onions?|scallions?)\b", "Onions, spring or scallions"
     " (includes tops and bulb), raw", "aromatic"),
    (r"\bshallots?\b", "Shallots, raw", "aromatic"),
    (r"\bcaramelized onions?\b", "Onions, cooked, boiled, drained,"
     " without salt", "aromatic"),
    (r"\bonions?\b", "Onions, raw", "aromatic"),
    (r"\btomato puree\b", "Tomato products, canned, puree, without salt"
     " added", "aromatic"),
    (r"\btomato(es)?\b", "Tomatoes, red, ripe, raw, year round average",
     "aromatic"),
    (r"\bsweet potato", "Sweet potato, raw, unprepared", "vegetable"),
    (r"\bpotato", "Potatoes, flesh and skin, raw", "vegetable"),
    (r"\bcarrots?\b", "Carrots, raw", "vegetable"),
    (r"\bred (and|yellow|bell)|red bell pepper|red capsicum\b",
     "Peppers, sweet, red, raw", "vegetable"),
    (r"\byellow bell pepper|yellow capsicum\b",
     "Peppers, sweet, yellow, raw", "vegetable"),
    (r"\b(bell peppers?|capsicum)\b", "Peppers, sweet, green, raw",
     "vegetable"),
    (r"\bmushrooms?\b", "Mushrooms, white, raw", "vegetable"),
    (r"\b(green beans|french beans|cluster beans|gawar|beans)\b",
     "Beans, snap, green, raw", "vegetable"),
    (r"\b(sweet corn|baby corn|corn kernels)\b",
     "Corn, sweet, yellow, raw", "vegetable"),
    (r"\bcauliflower\b", "Cauliflower, raw", "vegetable"),
    (r"\b(red|purple) cabbage\b", "Cabbage, red, raw", "vegetable"),
    (r"\b(bok choy|pak choi)\b", "Cabbage, chinese (pak-choi), raw",
     "vegetable"),
    (r"\bcabbage\b", "Cabbage, raw", "vegetable"),
    (r"\bbroccoli\b", "Broccoli, raw", "vegetable"),
    (r"\bcucumbers?\b", "Cucumber, with peel, raw", "vegetable"),
    (r"\b(eggplant|brinjal|aubergine)\b", "Eggplant, raw", "vegetable"),
    (r"\bdrumstick leaves\b", "Drumstick leaves, raw", "vegetable"),
    (r"\bdrumsticks?\b", "Drumstick pods, raw", "vegetable"),
    (r"\b(spinach|palak|amaranth leaves|greens|fenugreek leaves|methi"
     r" leaves|kale|arugula|rocket|patte|colocasia leaves|mooli ke patte"
     r"|bathua|sorrel|gongura|betel|leaves)\b",
     "Spinach, raw", "vegetable"),
    (r"\b(lettuce)\b", "Lettuce, iceberg (includes crisphead types), raw",
     "vegetable"),
    (r"\bpumpkin\b", "Pumpkin, raw", "vegetable"),
    (r"\bzucchini\b", "Squash, summer, zucchini, includes skin, raw",
     "vegetable"),
    (r"\bbeet", "Beets, raw", "vegetable"),
    (r"\b(okra|bhindi|ladies finger)\b", "Okra, raw", "vegetable"),
    (r"\bradish|mooli\b", "Radishes, raw", "vegetable"),
    (r"\b(karela|bitter gourd)\b", "Balsam-pear (bitter gourd), pods, raw",
     "vegetable"),
    (r"\b(gourd|lauki|tindora|chayote|chow chow|parwal|ash gourd)\b",
     "Gourd, white-flowered (calabash), raw", "vegetable"),
    (r"\bcelery\b", "Celery, raw", "vegetable"),
    (r"\bleeks?\b", "Leeks, (bulb and lower leaf-portion), raw",
     "vegetable"),
    (r"\basparagus\b", "Asparagus, raw", "vegetable"),
    (r"\bturnips?\b", "Turnips, raw", "vegetable"),
    (r"\b(knol khol|kohlrabi)\b", "Kohlrabi, raw", "vegetable"),
    (r"\bavocados?\b", "Avocados, raw, all commercial varieties", "fruit"),
    (r"\bolives?\b", "Olives, ripe, canned (small-extra large)", "condiment"),
    (r"\bcapers\b", "Capers, canned", "condiment"),
    (r"\b(yam|suran)\b", "Yam, raw", "vegetable"),
    (r"\b(colocasia|arbi|taro)\b", "Taro, raw", "vegetable"),
    (r"\b(lotus stem|lotus root)\b", "Lotus root, raw", "vegetable"),
    (r"\bjackfruit\b", "Jackfruit, raw", "vegetable"),
    (r"\braw banana|banana stem|banana flower|plantain\b",
     "Plantains, green, raw", "vegetable"),
    (r"\braw papaya|papaya\b", "Papayas, raw", "fruit"),
    (r"\bmixed vegetables\b",
     "Vegetables, mixed, frozen, unprepared", "vegetable"),

    # Fruit.
    (r"\bbananas?|nendra\b", "Bananas, raw", "fruit"),
    (r"\bmango", "Mangos, raw", "fruit"),
    (r"\bapples?\b", "Apples, raw, with skin", "fruit"),
    (r"\bpineapple juice\b", "Pineapple juice, canned or bottled,"
     " unsweetened, without added ascorbic acid", "dairy"),
    (r"\bpineapple\b", "Pineapple, raw, all varieties", "fruit"),
    (r"\bstrawberr", "Strawberries, raw", "fruit"),
    (r"\borange juice\b", "Orange juice, raw", "dairy"),
    (r"\boranges?\b", "Oranges, raw, all commercial varieties", "fruit"),
    (r"\bpomegranate\b", "Pomegranates, raw", "fruit"),
    (r"\bkiwi\b", "Kiwifruit, green, raw", "fruit"),
    (r"\bwatermelon\b", "Watermelon, raw", "fruit"),
    (r"\bgrapes\b", "Grapes, red or green (European type, such as Thompson"
     " seedless), raw", "fruit"),
    (r"\bblueberr", "Blueberries, raw", "fruit"),
    (r"\bapricots?\b", "Apricots, raw", "fruit"),
    (r"\bcherr", "Cherries, sweet, raw", "fruit"),
    (r"\bfigs?\b", "Figs, raw", "fruit"),
    (r"\bguavas?\b", "Guavas, common, raw", "fruit"),
    (r"\bpears?\b", "Pears, raw", "fruit"),
    (r"\bpeach", "Peaches, yellow, raw", "fruit"),
    (r"\b(amla|gooseberr)", "Gooseberries, raw", "fruit"),
    (r"\braspberr", "Raspberries, raw", "fruit"),
    (r"\bplums?\b", "Plums, raw", "fruit"),
    (r"\b(musk ?melon|cantaloupe)\b", "Melons, cantaloupe, raw", "fruit"),
    (r"\b(lemons?|limes?|lemon wedges)\b", "Lemons, raw, without peel",
     "herb"),
    (r"\b(mixed fruits|fresh fruits|fruit)\b", "Apples, raw, with skin",
     "fruit"),

    # Grains, flours, bread, pasta.
    (r"\b(all purpose flour|all-purpose flour|maida|plain flour)\b",
     "Wheat flour, white, all-purpose, enriched, bleached", "grain"),
    (r"\b(whole wheat flour|atta|wheat flour|wheat bran|wheat berries"
     r"|whole wheat)\b(?! bread)", "Wheat flour, whole-grain", "grain"),
    (r"\bgram flour|besan\b",
     "Chickpea flour (besan)", "grain"),
    (r"\b(corn flour|cornflour|corn starch|cornstarch|custard powder|arrowroot)\b",
     "Cornstarch", "condiment"),
    (r"\b(corn meal|cornmeal|makki|polenta)\b",
     "Cornmeal, whole-grain, yellow",
     "grain"),
    (r"\brice flour|rice rava|idli rava\b", "Rice flour, white", "grain"),
    (r"\b(semolina|sooji|suji|rava|chiroti)\b", "Semolina, enriched", "grain"),
    (r"\b(oats|oatmeal|muesli|granola)\b",
     "Cereals, oats, regular and quick, not fortified, dry", "grain"),
    (r"\bbuckwheat|kuttu\b", "Buckwheat flour, whole-groat", "grain"),
    (r"\b(jowar|sorghum)\b", "Sorghum flour, whole-grain", "grain"),
    (r"\b(ragi|finger millet|bajra|pearl millet|millet|rajgira|amaranth"
     r" flour)\b", "Millet, raw", "grain"),
    (r"\b(broken wheat|dalia|bulgur)\b", "Bulgur, dry", "grain"),
    (r"\bquinoa\b", "Quinoa, uncooked", "grain"),
    (r"\bcouscous\b", "Couscous, dry", "grain"),
    (r"\bbarley\b", "Barley, pearled, raw", "grain"),
    (r"\b(tapioca|sago|sabudana)\b", "Tapioca, pearl, dry", "grain"),
    (r"\bbrown rice|red matta|black rice\b", "Rice, brown, long-grain, raw",
     "grain"),
    (r"\bcooked rice\b", "Rice, white, long-grain, regular, enriched,"
     " cooked", "grain"),
    (r"\bpuffed rice|murmura\b", "Cereals ready-to-eat, rice, puffed,"
     " fortified", "grain"),
    (r"\b(rice noodles|rice vermicelli|rice paper)\b", "Rice noodles, dry",
     "grain"),
    (r"\b(poha|flattened rice|rice)\b",
     "Rice, white, long-grain, regular, raw, unenriched", "grain"),
    (r"\begg noodles\b", "Noodles, egg, dry, enriched", "grain"),
    (r"\b(pasta|spaghetti|penne|macaroni|fusilli|noodles|vermicelli"
     r"|semiya)\b", "Pasta, dry, enriched", "grain"),
    (r"\b(tortillas?|taco shells?|pita)\b",
     "Tortillas, ready-to-bake or -fry, flour", "grain"),
    (r"\bcorn flakes\b", "Cereals ready-to-eat, RALSTON Corn Flakes", "grain"),
    (r"\b(whole wheat bread|brown bread|multigrain bread)\b",
     "Bread, whole-wheat, commercially prepared", "grain"),
    (r"\b(bread|buns?|pav|baguette|loaf|croutons|bread crumbs|bagels?"
     r"|pizza base|lasagna|roti|phulka|chapati|wrappers?|puris?|papads?"
     r"|crackers)\b",
     "Bread, white, commercially prepared (includes soft bread crumbs)",
     "grain"),
    (r"\b(biscuits?|cookies)\b", "Cookies, graham crackers, plain or"
     " honey (includes cinnamon)", "nut"),
    (r"\b(sev|boondi|bhujia)\b", "Chickpea flour (besan)", "nut"),
]


# USDA nutrient numbers: energy (kcal), protein, total fat, carbohydrate,
# saturated fat, total sugars, dietary fiber and sodium (mg). A value USDA
# does not report for a food is saved as 0.
NUTRIENTS = ("208", "203", "204", "205", "606", "269", "291", "307")


def load_usda(path):
    """Returns SR Legacy foods with energy, as description -> values."""
    foods = json.loads(Path(path).read_text())["SRLegacyFoods"]
    table = {}
    for food in foods:
        values = {}
        for item in food["foodNutrients"]:
            number = item.get("nutrient", {}).get("number")
            if number in NUTRIENTS and "amount" in item:
                values[number] = item["amount"]
        if "208" in values:
            table[food["description"]] = {
                "fdc_id": food["fdcId"],
                "kcal": values.get("208", 0),
                "protein_g": values.get("203", 0),
                "fat_g": values.get("204", 0),
                "carbs_g": values.get("205", 0),
                "saturated_fat_g": values.get("606", 0),
                "sugars_g": values.get("269", 0),
                "fiber_g": values.get("291", 0),
                "sodium_mg": values.get("307", 0),
            }
    return table


def find_food(table, description):
    """Finds the USDA food whose description starts with the given text."""
    if description in table:
        return description
    matches = sorted(d for d in table if d.startswith(description))
    return matches[0] if matches else None


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    table = load_usda(sys.argv[1])
    recipes = json.loads(RECIPES.read_text())
    counts = {}
    for recipe in recipes:
        for name in (recipe.get("ingredients") or "").split("|"):
            name = name.strip().lower()
            if name:
                counts[name] = counts.get(name, 0) + 1

    compiled = [(re.compile(p), d, g) for p, d, g in RULES]
    missing_foods = sorted({d for _, d, _ in RULES
                            if find_food(table, d) is None})
    if missing_foods:
        sys.exit("USDA descriptions not found:\n  "
                 + "\n  ".join(missing_foods))

    ingredients = {}
    unmatched = []
    for name in sorted(counts):
        rule = next(((d, g) for p, d, g in compiled if p.search(name)), None)
        if rule is None:
            unmatched.append(name)
            continue
        description, group = rule
        food_description = find_food(table, description)
        food = table[food_description]
        ingredients[name] = {
            "usda_description": food_description,
            "fdc_id": food["fdc_id"],
            "portion_g": PORTIONS[group],
            "kcal_per_100g": food["kcal"],
            "protein_g_per_100g": food["protein_g"],
            "fat_g_per_100g": food["fat_g"],
            "carbs_g_per_100g": food["carbs_g"],
            "saturated_fat_g_per_100g": food["saturated_fat_g"],
            "sugars_g_per_100g": food["sugars_g"],
            "fiber_g_per_100g": food["fiber_g"],
            "sodium_mg_per_100g": food["sodium_mg"],
        }

    OUTPUT.write_text(json.dumps({
        "source": "USDA FoodData Central, SR Legacy (April 2018),"
                  " https://fdc.nal.usda.gov",
        "note": "Values are per 100 g. portion_g is the assumed amount of"
                " the ingredient in one serving, since the recipe catalog"
                " lists ingredient names without amounts.",
        "ingredients": ingredients,
    }, indent=1, sort_keys=False) + "\n")

    uses = sum(counts.values())
    matched_uses = sum(counts[n] for n in ingredients)
    print(f"matched {len(ingredients)} of {len(counts)} ingredient names,"
          f" {100 * matched_uses / uses:.1f}% of ingredient uses")
    print("most used unmatched:", ", ".join(
        sorted(unmatched, key=lambda n: -counts[n])[:40]))


if __name__ == "__main__":
    main()
