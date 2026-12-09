package dev.accs.shinypokedolls;

public final class BridgeTest {
    public static void main(String[] args) {
        var pairs = new DollPairs();
        require(pairs.entries().size() == 164, "all 164 native doll pairs");
        require("pokedoll_shiny_bulbasaur_posed".equals(pairs.target("pokedoll_bulbasaur_posed")), "posed doll");
        require("gigantic_pokedoll_shiny_calyrex_animated".equals(pairs.target("gigantic_pokedoll_calyrex_animated")), "gigantic animated doll");
        require("shiny_applin_basket".equals(pairs.target("applin_basket")), "special variant");
        require(pairs.target("pokedoll_washing_machine") == null, "unsupported doll has no invented shiny");
        require(pairs.target("pokeblock_bulbasaur") == null, "ordinary decorative blocks excluded");
        for (var pair : pairs.entries().entrySet()) {
            require(pairs.isShiny(pair.getValue()), "shiny recognized");
            require(pairs.target(pair.getValue()) == null, "no double conversion");
            require(!pairs.isShiny(pair.getKey()), "normal recognized");
        }
        System.out.println("PASS: 164 native variants, sizes, poses, shiny recognition and exclusions");
    }
    private static void require(boolean value, String label) {
        if (!value) throw new AssertionError(label);
    }
}
