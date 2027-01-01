package org.altadoon.gt6x.features.metallurgy;

import gregapi.code.ICondition;
import gregapi.code.ItemStackContainer;
import gregapi.code.TagData;
import gregapi.data.*;
import gregapi.data.CS.BlocksGT;
import gregapi.data.CS.FluidsGT;
import gregapi.item.prefixitem.PrefixItem;
import gregapi.lang.LanguageHandler;
import gregapi.oredict.*;
import gregapi.oredict.configurations.IOreDictConfigurationComponent;
import gregapi.oredict.configurations.OreDictConfigurationComponent;
import gregapi.recipes.IRecipeMapHandler;
import gregapi.recipes.Recipe;
import gregapi.recipes.handlers.RecipeMapHandlerMaterial;
import gregapi.render.BlockTextureCopied;
import gregapi.tileentity.connectors.MultiTileEntityPipeFluid;
import gregapi.tileentity.machines.MultiTileEntityBasicMachine;
import gregapi.tileentity.multiblocks.MultiTileEntityMultiBlockPart;
import gregapi.util.CR;
import gregapi.util.OM;
import gregapi.util.ST;
import gregapi.util.UT;
import gregapi.worldgen.WorldgenObject;
import gregapi.worldgen.WorldgenOresLarge;
import gregtech.tileentity.tools.MultiTileEntityAnvil;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.fluids.FluidStack;
import org.altadoon.gt6x.Gt6xMod;
import org.altadoon.gt6x.common.*;
import org.altadoon.gt6x.common.items.ILx;
import org.altadoon.gt6x.common.utils.Code;
import org.altadoon.gt6x.features.GT6XFeature;
import org.altadoon.gt6x.features.crucibles.Crucibles;
import org.altadoon.gt6x.features.electronics.Electronics;
import org.altadoon.gt6x.features.electronics.MultiItemsElectronics;
import org.altadoon.gt6x.features.metallurgy.multiblocks.*;
import org.altadoon.gt6x.features.metallurgy.utils.RecipeMapHandlerPrefixSintering;
import org.altadoon.gt6x.features.metallurgy.utils.RecyclingProcessingSublimation;

import java.util.*;

import static gregapi.data.CS.*;
import static gregapi.data.OP.*;
import static gregapi.data.TD.Atomic.ANTIMATTER;
import static gregapi.data.TD.Prefix.*;
import static gregapi.data.TD.Processing.BLACKLISTED_SMELTER;
import static gregapi.data.TD.Processing.EXTRUDER;
import static gregapi.oredict.OreDictMaterialCondition.fullforge;
import static org.altadoon.gt6x.Gt6xMod.MOD_ID;

public class Metallurgy extends GT6XFeature {
	public static final String FEATURE_NAME = "Metallurgy";

	public static OreDictPrefix sinter = null;

	@Override
	public String name() {
		return FEATURE_NAME;
	}

	/** GT6 creates its molten fluids during its own preInit using the melting points at that time. MTx must not be used yet! */
	@Override
	public void beforeGt6PreInit() {
		changeIronAlloys();
	}

	@Override
	public void preInit() {
		createPrefixes();
		changeMaterialProperties();
		changeByProducts();
	}

	@Override
	public void afterGt6PreInit() {
		changeAlloySmeltingRecipes();
		OreDictManager.INSTANCE.addListener(new RecyclingProcessingSublimation());
	}

	@Override
	public void beforeGt6Init() {
		// The GT API buffers OreDict registrations until its own init, so the Black Sand item data only exists from here on
		registerIronsand();
	}

	@Override
	public void init() {}

	@Override
	public void afterGt6Init() {
		// GT6 MTEs (e.g. the fire bricks block used by the blast furnace parts) only get their item data during GT6 init
		addMTEs();
	}

	@Override
	public void beforeGt6PostInit() {
		addOverrideRecipes();
	}

	@Override
	public void postInit() {
		addRecipes();
		changePrefixNames();
		overrideWorldgen();
	}

	@Override
	public void afterGt6PostInit() {
		changeRecipes();
	}

	private void createPrefixes() {
		sinter = OreDictPrefix.createPrefix("sinter")
				.setCategoryName("Sinters")
				.setLocalItemName("", " Sinter")
				.setCondition(ICondition.FALSE)
				.setMaterialStats(-1, U)
				.forceItemGeneration(MT.Fe2O3, MT.OREMATS.Magnetite, MTx.Ironsand, MT.OREMATS.BasalticMineralSand, MT.OREMATS.GraniticMineralSand, MTx.FeO,
					MT.OREMATS.Garnierite, MT.OREMATS.Cassiterite, MT.OREMATS.Chromite, MT.OREMATS.Malachite, MTx.PbO, MTx.ZnO, MT.MnO2, MTx.MnO, MTx.Co3O4, MTx.CoO, MTx.Sb2O3,
					MTx.SiliceousHematite, MTx.SiliceousMagnetite, MTx.SiliceousWuestite, MTx.Bixbyite, MT.OREMATS.Ferrovanadium)
				.add(TOOLTIP_MATERIAL, UNIFICATABLE);
		PrefixItem item = new PrefixItem(MOD_ID, MD.GT.mID, "gt6x.meta.sinter" , sinter); if (COMPAT_FR != null) COMPAT_FR.addToBackpacks("miner", ST.make(item, 1, W));

		// Black Sand is the Ironsand Dust Block
		blockDust.disableItemGeneration(MTx.Ironsand);
	}

	private void registerIronsand() {
		// GT6 registered Black Sand as Magnetite, so remove that association and register it as Ironsand instead
		ItemStack blackSand = ST.make(BlocksGT.Sands, 1, 0);
		Map<?, ?> itemData = (Map<?, ?>) UT.Reflection.getFieldContent(OreDictManager.INSTANCE, "sItemStack2DataMap");
		Map<?, ?> unificationTargets = (Map<?, ?>) UT.Reflection.getFieldContent(OreDictManager.INSTANCE, "sName2StackMap");
		if (itemData != null) itemData.remove(new ItemStackContainer(blackSand));
		if (unificationTargets != null) unificationTargets.remove(blockDust.dat(MT.OREMATS.Magnetite).toString());

		OM.reg(blockDust, MTx.Ironsand, blackSand);
		OreDictItemData data = OM.anydata(blackSand);
		if (data == null || data.mMaterial == null || data.mMaterial.mMaterial != MTx.Ironsand)
				Log.LOG.warn("Failed to register Black Sand as Ironsand, its item data is: {}", data);
		MTx.Ironsand.mTextureDust = BlockTextureCopied.get(BlocksGT.Sands, SIDE_TOP, 0);
	}

	/** number of oxygen atoms in one formula unit of the material */
	private static long oxygenCount(OreDictMaterial mat) {
		if (mat == MT.OREMATS.Ferrovanadium) return 4; // a mixture of Fe3O4 and a bit of V2O5 (4.1 O per 7 U)
		return mat.mComponents.getUndividedComponents().stream().filter(x -> x.mMaterial.mID == MT.O.mID).findAny().get().mAmount / U;
	}

	private static OreDictMaterial[][] mineralSands() {
		// {sand, secondary component}
		return new OreDictMaterial[][] {
				{MTx.Ironsand, MT.Sand},
				{MT.OREMATS.BasalticMineralSand, MT.STONES.Basalt},
				{MT.OREMATS.GraniticMineralSand, MT.STONES.GraniteBlack},
		};
	}

	/** The compositions are set here too, because that resets the melting point */
	private void changeIronAlloys() {
		final long feBoilingPoint = MT.Fe.mBoilingPoint;
		MT.PigIron.uumMcfg(5, MT.Fe, 5*U, MT.C, U).heat(1445, feBoilingPoint).remove(TD.ItemGenerator.MOLTEN); // MTx adds the molten fluid with a different temperature
		MT.IronCast.setMcfg(8, MT.Fe, 8*U, MT.C, U).heat(1260+C, feBoilingPoint);
		MT.WroughtIron.heat(MT.Fe.mMeltingPoint, feBoilingPoint);
		MT.Steel.uumMcfg(100, MT.Fe, 100*U, MT.C, U).heat(1780, feBoilingPoint);
		ANY.Steel.heat(MT.Steel);
		MT.DamascusSteel.uumMcfg(100, MT.Fe, 100*U, MT.C, U).heat(MT.Steel);
		MT.StainlessSteel.heat(1800, feBoilingPoint);
		// Vanadiumsteel (Steel4V) turns into the master alloy that vanadium is added to steel with. It is hard, but far too brittle for good tools.
		MT.VanadiumSteel.uumMcfg(0, MT.Fe, U, MT.V, U).heat(1750, feBoilingPoint).qual(3, 3.0, 64, 1).setLocal("Ferrovanadium");
		// The C in steels does not add to the amount, so that alloying them does not create or destroy other elements
		MT.HSLA.uumMcfg(100, MT.Fe, 96*U, MT.C, U, MT.Mn, 2*U, MT.Si, U, MT.V, U).hide(false)
				.tooltip("Fe" + NUM_SUB[96] + "CMn" + NUM_SUB[2] + "Si(V,Nb,Ti)"); // microalloyed with any one of V, Nb or Ti, see changeAlloySmeltingRecipes()

		// Basic high-speed steel (T1), which the special grades in MTx are based on
		MT.TungstenSteel.uumMcfg(144, MT.Fe, 124*U, MT.C, 4*U, MT.W, 9*U, MT.Cr, 6*U, MT.V, 2*U, MT.Mn, 2*U, MT.Si, U).heat(2086, feBoilingPoint).qual(3, 10.0, 5120, 3);
		MT.TungstenCarbide.qual(3, 14.0, 5120, 3);
		MT.HSSE.heat(MT.TungstenSteel).qual(3, 12.0,  6144, 4);
		MT.HSSS.heat(MT.TungstenSteel).qual(3, 14.0, 12288, 4);
		// Ground from HSS-M rods, so it only exists as rods, bolts and screws
		MT.HSSG.heat(MT.TungstenSteel).qual(3, 12.0,  7168, 4);
		for (TagData tag : TD.ItemGenerator.G_INGOT_MACHINE) if (tag != TD.ItemGenerator.STICKS) MT.HSSG.remove(tag);
		for (TagData tag : new TagData[] {TD.ItemGenerator.RAILS, TD.Processing.SMITHABLE, TD.Processing.EXTRUDER}) MT.HSSG.remove(tag);
	}

	private void changeMaterialProperties() {
		for (OreDictMaterial mat : new OreDictMaterial[]{ MT.PigIron, MT.OREMATS.Cassiterite, MT.OREMATS.Garnierite, MT.OREMATS.Cobaltite, MT.OREMATS.Barite, MT.OREMATS.Celestine, MT.MnO2 }) {
			mat.setSmelting(mat, U);
		}

		MT.PigIron.setPulver(MT.PigIron, U);

		// GT6 gives it sharpness and power
		MT.VanadiumSteel.mEnchantmentWeapons.clear();
		MT.VanadiumSteel.mEnchantmentAmmo.clear();
		MT.VanadiumSteel.mEnchantmentRanged.clear();

		for (OreDictMaterial removeElectro : new OreDictMaterial[] { MT.Olivine, MT.OREMATS.Garnierite, MT.OREMATS.Smithsonite, MT.OREMATS.Cassiterite, MT.OREMATS.Wollastonite, MT.Phosphorite, MT.Apatite, MT.OREMATS.Sperrylite, MT.OREMATS.Malachite, MT.Azurite, MT.OREMATS.Barite, MT.OREMATS.Celestine, MT.OREMATS.Pollucite, MT.OREMATS.Lepidolite }) {
			removeElectro.remove(TD.Processing.ELECTROLYSER);
		}
		for (OreDictMaterial removeCent : new OreDictMaterial[] { MT.Phosphorus, MT.PhosphorusBlue, MT.PhosphorusWhite, MT.PhosphorusRed, MT.OREMATS.Ferrovanadium, MT.VanadiumSteel, MT.HSLA }) {
			removeCent.remove(TD.Processing.CENTRIFUGE);
		}

		// to make smelting bloom in crucibles easier
		MT.OREMATS.Magnetite.heat(MT.Fe2O3);

		MT.OREMATS.BasalticMineralSand.setMcfg(0, MT.OREMATS.Magnetite, 7*U, MT.STONES.Basalt      , 3*U);
		MT.OREMATS.GraniticMineralSand.setMcfg(0, MT.OREMATS.Magnetite, 7*U, MT.STONES.GraniteBlack, 3*U);
		MT.OREMATS.Ferrovanadium.setMcfg(0, MT.OREMATS.Magnetite, 7*10*U, MT.V2O5, 7*U);

		if (galvanizedSteelNeedsHSLA())
			MT.SteelGalvanized.setMcfg(9, MT.HSLA, 9*U, MT.Zn, U).heat(MT.HSLA).setSmelting(MT.HSLA, U).setForging(MT.HSLA, U);

		// to prevent smelting As in a smelter to liquid (it should sublime)
		MT.As.put(BLACKLISTED_SMELTER);
		MT.OREMATS.Realgar.put(BLACKLISTED_SMELTER);
	}

	/** Without electricity, HSLA needs FeV made from vanadium slag, and Crucibles to reduce it in. */
	private static boolean galvanizedSteelNeedsHSLA() {
		return Gt6xMod.isEnabled(Crucibles.class);
	}

	private boolean containsSulfur(OreDictMaterial mat) {
		if (mat == null || mat.mComponents == null) return false;
		for (OreDictMaterialStack component : mat.mComponents.getComponents()) {
			if (component.mMaterial.mID == MT.S.mID) return true;
		}
		return false;
	}

	private void changeByProducts() {
		for (OreDictMaterial mat : MT.ALL_MATERIALS_REGISTERED_HERE) {
			ListIterator<OreDictMaterial> it = mat.mByProducts.listIterator();
			while (it.hasNext()) {
				OreDictMaterial byproduct = it.next();
				OreDictMaterial newByproduct;
				if (byproduct.mID == MT.As.mID) {
					newByproduct = MT.OREMATS.Realgar;
				} else if (byproduct.mID == MT.Ni.mID) {
					if (containsSulfur(mat)) newByproduct = MT.OREMATS.Pentlandite;
					else newByproduct = MT.OREMATS.Garnierite;
				} else if (byproduct.mID == MT.Pb.mID) {
					if (containsSulfur(mat)) newByproduct = MT.OREMATS.Galena;
					else newByproduct = MTx.Massicot;
				} else if (byproduct.mID == MT.Zn.mID) {
					if (containsSulfur(mat)) newByproduct = MT.OREMATS.Sphalerite;
					else newByproduct = MTx.Zincite;
				} else if (byproduct.mID == MT.Sb.mID) {
					newByproduct = MT.OREMATS.Stibnite;
				} else if (byproduct.mID == MT.Co.mID) {
					newByproduct = MT.OREMATS.Cobaltite;
				} else if (byproduct.mID == MT.Cd.mID ||
						   byproduct.mID == MT.Se.mID ||
						   byproduct.mID == MT.Ga.mID ||
						   byproduct.mID == MT.In.mID ||
						   byproduct.mID == MT.Ge.mID ||
						   byproduct.mID == MT.Li.mID ||
						   byproduct.mID == MT.Na.mID ||
						   byproduct.mID == MT.K.mID ||
						   byproduct.mID == MT.Rb.mID ||
						   byproduct.mID == MT.Cs.mID ||
						   byproduct.mID == MT.Be.mID ||
						   byproduct.mID == MT.Mg.mID ||
						   byproduct.mID == MT.Ca.mID ||
						   byproduct.mID == MT.Sr.mID ||
						   byproduct.mID == MT.Ba.mID
				) {
					newByproduct = null;
				} else {
					continue;
				}

				// Don't add byproducts of itself
				if (newByproduct != null && newByproduct.mID != mat.mID) {
					it.set(newByproduct);
				} else {
					it.remove();
				}
			}
		}

		MT.OREMATS.Barite.addOreByProducts(MT.OREMATS.Celestine, MT.Gypsum);
		MT.OREMATS.Celestine.addOreByProducts(MT.Gypsum);
		MTx.FeCO3.addOreByProducts(MTx.MnCO3, MT.OREMATS.Smithsonite, MT.MgCO3, MT.OREMATS.Barite, MT.CaF2);
		MTx.MnCO3.addOreByProducts(MTx.FeCO3, MT.OREMATS.Smithsonite, MT.MgCO3, MT.OREMATS.Barite, MT.CaF2);
		MT.OREMATS.Magnetite.addOreByProducts(MTx.Bixbyite);
		MT.Fe2O3.addOreByProducts(MTx.Bixbyite);
	}

	private void removeAlloySmeltingRecipe(OreDictMaterial mat) {
		mat.remove(TD.Processing.CRUCIBLE_ALLOY);

		for (IOreDictConfigurationComponent comp : mat.mAlloyCreationRecipes) {
			for (OreDictMaterialStack tMaterial : comp.getUndividedComponents()) {
				tMaterial.mMaterial.mAlloyComponentReferences.remove(mat);
			}
		}
		mat.mAlloyCreationRecipes.clear();
	}

	private void changeAlloySmeltingRecipes() {
		for (OreDictMaterial mat : new OreDictMaterial[]{ MT.Si, MT.Fe, MT.WroughtIron, MT.Steel, MT.MeteoricSteel, MT.StainlessSteel, MT.VanadiumSteel, MT.TungstenSteel, MT.HSSG, MT.HSSE, MT.HSSS, MT.TungstenCarbide, MT.Ta4HfC5, MT.SiC, MT.Vibramantium, MT.YttriumBariumCuprate }) {
			removeAlloySmeltingRecipe(mat);
		}

		MTx.Alusil.addAlloyingRecipe(new OreDictConfigurationComponent(16, OM.stack(MT.Al, 6*U), OM.stack(MT.Si, 3*U), OM.stack(MT.AluminiumBrass, 4*U), OM.stack(MT.Magnalium, 3*U)));
		if (!MT.AluminiumAlloy.mHidden) {
			MTx.Alusil.addAlloyingRecipe(new OreDictConfigurationComponent(80, OM.stack(MT.AluminiumAlloy, 55*U), OM.stack(MT.Si, 124*U9), OM.stack(MT.Cu, 5*U), OM.stack(MT.Mg, 5*U)));
			MTx.Alusil.addAlloyingRecipe(new OreDictConfigurationComponent(80, OM.stack(MT.AluminiumAlloy, 30*U), OM.stack(MT.AluminiumBrass, 20*U), OM.stack(MT.Magnalium, 15*U), OM.stack(MT.Si, 129*U9)));
		}
		MTx.Hastelloy.addAlloyingRecipe(new OreDictConfigurationComponent(45, OM.stack(MT.Nichrome, 30*U), OM.stack(MT.Ultimet, 9*U), OM.stack(MT.Mo, 4*U), OM.stack(MT.Cr, 2*U)));
		MT .Ultimet  .addAlloyingRecipe(new OreDictConfigurationComponent(45, OM.stack(MT.Co, 24*U), OM.stack(MTx.Hastelloy, 9*U), OM.stack(MT.Cr, 8*U), OM.stack(MT.Mo, 4*U)));
		MTx.Ti6Al4V  .addAlloyingRecipe(new OreDictConfigurationComponent(28*7, OM.stack(MT.Ti, 159*U), OM.stack(MT.TitaniumAluminide, 9*U), OM.stack(MT.V, 7*U)));
		if (!MT.AluminiumAlloy.mHidden)
			MTx.A6061    .addAlloyingRecipe(new OreDictConfigurationComponent(100, OM.stack(MT.Al, 46*U), OM.stack(MT.AluminiumAlloy, 45*U), OM.stack(MT.AluminiumBrass, 4*U), OM.stack(MT.Magnalium, 3*U), OM.stack(MT.Cr, U)));
		MTx.A6061    .addAlloyingRecipe(new OreDictConfigurationComponent(100, OM.stack(MT.Al, 91*U), OM.stack(MT.Si, U), OM.stack(MT.AluminiumBrass, 4*U), OM.stack(MT.Magnalium, 3*U), OM.stack(MT.Cr, U)));
		MTx.A6061    .addAlloyingRecipe(new OreDictConfigurationComponent(300, OM.stack(MT.Al, 233*U), OM.stack(MTx.Alusil, 45*U), OM.stack(MT.AluminiumBrass, 8*U), OM.stack(MT.Magnalium, 6*U), OM.stack(MT.Cr, 3*U)));

		MT.Sn.addAlloyingRecipe(new OreDictConfigurationComponent(3, OM.stack(MT.OREMATS.Cassiterite, 4*U), OM.stack(MT.C, 8*U)));
		MT.Ni.addAlloyingRecipe(new OreDictConfigurationComponent(3, OM.stack(MT.OREMATS.Garnierite , 4*U), OM.stack(MT.C, 4*U)));
		MT.Pb.addAlloyingRecipe(new OreDictConfigurationComponent(3, OM.stack(MTx.PbO, 4*U), OM.stack(MT.C, 2*U)));
		MT.Zn.addAlloyingRecipe(new OreDictConfigurationComponent(3, OM.stack(MTx.ZnO, 4*U), OM.stack(MT.C, 2*U)));

		// Bloomery
		MTx.SpongeIron.addAlloyingRecipe(new OreDictConfigurationComponent(3, OM.stack(MTx.FeO                       , 4 *U), OM.stack(MT.C, 4 *U)));
		MTx.SpongeIron.addAlloyingRecipe(new OreDictConfigurationComponent(3, OM.stack(MT.Fe2O3                      , 5 *U), OM.stack(MT.C, 4 *U)));
		MTx.SpongeIron.addAlloyingRecipe(new OreDictConfigurationComponent(9, OM.stack(MT.OREMATS.Magnetite          , 14*U), OM.stack(MT.C, 12*U)));

		// Carburisation of Meteoric Iron
		MTx.MeteoricCementite.addAlloyingRecipe(new OreDictConfigurationComponent(1, OM.stack(MT.MeteoricIron, U), OM.stack(MT.C, U3)));

		// Pig Iron to Cast Iron without air
		MT.IronCast.addAlloyingRecipe(new OreDictConfigurationComponent(8 , OM.stack(MT.PigIron, 5*U), OM.stack(MT.Fe, 3*U)));
		MT.IronCast.addAlloyingRecipe(new OreDictConfigurationComponent(8 , OM.stack(MT.PigIron, 5*U), OM.stack(MT.WroughtIron, 3*U)));
//        MT.IronCast.addAlloyingRecipe(new OreDictConfigurationComponent(38, OM.stack(MT.PigIron, 23*U), OM.stack(MT.Steel, 15*U)));

		// Cast Iron to Wrought Iron
//        MT.WroughtIron.addAlloyingRecipe(new OreDictConfigurationComponent(9 , OM.stack(MT.IronCast, 8*U), OM.stack(MTx.FeO, 2*U)));
//        MT.WroughtIron.addAlloyingRecipe(new OreDictConfigurationComponent(26, OM.stack(MT.IronCast, 24*U), OM.stack(MT.Fe2O3, 5*U)));
//        MT.WroughtIron.addAlloyingRecipe(new OreDictConfigurationComponent(35, OM.stack(MT.IronCast, 32*U), OM.stack(MT.OREMATS.Magnetite, 7*U)));

		// Steel to Wrought Iron
		MT.WroughtIron.addAlloyingRecipe(new OreDictConfigurationComponent(101, OM.stack(MT.Steel, 100*U), OM.stack(MTx.FeO, 2*U)));
		MT.WroughtIron.addAlloyingRecipe(new OreDictConfigurationComponent(302, OM.stack(MT.Steel, 300*U), OM.stack(MT.Fe2O3, 5*U)));
		MT.WroughtIron.addAlloyingRecipe(new OreDictConfigurationComponent(403, OM.stack(MT.Steel, 400*U), OM.stack(MT.OREMATS.Magnetite, 7*U)));
		MT.MeteoricIron.addAlloyingRecipe(new OreDictConfigurationComponent(101, OM.stack(MT.MeteoricSteel, 100*U), OM.stack(MTx.FeO, 2*U)));
		MT.MeteoricIron.addAlloyingRecipe(new OreDictConfigurationComponent(302, OM.stack(MT.MeteoricSteel, 300*U), OM.stack(MT.Fe2O3, 5*U)));
		MT.MeteoricIron.addAlloyingRecipe(new OreDictConfigurationComponent(403, OM.stack(MT.MeteoricSteel, 400*U), OM.stack(MT.OREMATS.Magnetite, 7*U)));

		// Crucible steel (damascus)
		MT.DamascusSteel.addAlloyingRecipe(new OreDictConfigurationComponent(100, OM.stack(MT.IronCast, 8*U), OM.stack(MT.WroughtIron, 92*U)));
		MT.DamascusSteel.addAlloyingRecipe(new OreDictConfigurationComponent(100, OM.stack(MT.C, U), OM.stack(MT.WroughtIron, 100*U)));

		// Steel Alloys
		MT.StainlessSteel.addAlloyingRecipe(new OreDictConfigurationComponent(18, OM.stack(MT.Steel,10*U), OM.stack(MTx.FeCr2, 6*U), OM.stack(MT.Invar, 12*U), OM.stack(MTx.LCFM, 4*U)));
		MT.StainlessSteel.addAlloyingRecipe(new OreDictConfigurationComponent(72, OM.stack(MT.Steel,37*U), OM.stack(MT.Nichrome, 10*U), OM.stack(MTx.FeCr2, 9*U), OM.stack(MTx.LCFM, 16*U)));

		MTx.LCFM.addAlloyingRecipe(new OreDictConfigurationComponent(2, OM.stack(MT.Steel, U), OM.stack(MT.Mn, U)));
		MT.Invar.addAlloyingRecipe(new OreDictConfigurationComponent(3, OM.stack(MT.Steel,2*U), OM.stack(MT.Ni, U)));

		MT.TinAlloy.addAlloyingRecipe(new OreDictConfigurationComponent(2, OM.stack(MT.Steel, U), OM.stack(MT.Sn, U)));
		MT.Kanthal.addAlloyingRecipe(new OreDictConfigurationComponent(3, OM.stack(MT.Steel, U), OM.stack(MT.Al, U), OM.stack(MT.Cr, U)));
		MT.Kanthal.addAlloyingRecipe(new OreDictConfigurationComponent(6, OM.stack(MT.Steel, U), OM.stack(MT.Al, 2*U), OM.stack(MTx.FeCr2, 3*U)));
		MT.Angmallen.addAlloyingRecipe(new OreDictConfigurationComponent(2, OM.stack(MT.Steel, U), OM.stack(MT.Au, U)));

		// Electrical Steel (Fe15Si) from Si or ferrosilicon. Replaces the GT6 1:1 Steel:Si and MeteoricSteel:Si recipes (added in MT.TECH.init), keeping the crucible alloying tag.
		for (IOreDictConfigurationComponent comp : MT.ElectricalSteel.mAlloyCreationRecipes) {
			for (OreDictMaterialStack component : comp.getUndividedComponents()) {
				component.mMaterial.mAlloyComponentReferences.remove(MT.ElectricalSteel);
			}
		}
		MT.ElectricalSteel.mAlloyCreationRecipes.clear();

		for (OreDictMaterial steel : new OreDictMaterial[] {MT.Steel, MT.MeteoricSteel}) {
			MT.ElectricalSteel.addAlloyingRecipe(new OreDictConfigurationComponent(16, OM.stack(steel, 15*U), OM.stack(MT.Si   , U)));
			MT.ElectricalSteel.addAlloyingRecipe(new OreDictConfigurationComponent(4, OM.stack(steel, 3*U), OM.stack(MTx.Fe3Si, U)));
			// Ferrovanadium from V metal
			MT.VanadiumSteel.addAlloyingRecipe(new OreDictConfigurationComponent(2, OM.stack(steel, U), OM.stack(MT.V, U)));
		}

		// back to ferrosilicon by adding Si: Fe15Si + 4 Si -> 5 Fe3Si or 3 Fe + Si -> Fe3Si
		MTx.Fe3Si.addAlloyingRecipe(new OreDictConfigurationComponent(5, OM.stack(MT.ElectricalSteel, 4*U), OM.stack(MT.Si, U)));
		MTx.Fe3Si.addAlloyingRecipe(new OreDictConfigurationComponent(4, OM.stack(MT.Steel, 3*U), OM.stack(MT.Si, U)));

		// HSLA: Fe96Mn2Si(V,Nb,Ti), ignoring the carbon content. Steel and Fe3Si may alloy into Electrical Steel first, the ratios remain correct in that case.
		MT.HSLA.addAlloyingRecipe(new OreDictConfigurationComponent(100, OM.stack(MT.Steel, 90*U), OM.stack(MTx.Fe3Si         , 4*U), OM.stack(MTx.LCFM, 4*U), OM.stack(MT.VanadiumSteel, 2*U)));
		MT.HSLA.addAlloyingRecipe(new OreDictConfigurationComponent(100, OM.stack(MT.Steel, 78*U), OM.stack(MT.ElectricalSteel, 16*U), OM.stack(MTx.LCFM, 4*U), OM.stack(MT.VanadiumSteel, 2*U)));
		MT.HSLA.addAlloyingRecipe(new OreDictConfigurationComponent(100, OM.stack(MT.Steel, 93*U), OM.stack(MTx.SiMn, 5*U), OM.stack(MT.VanadiumSteel, 2*U)));
		// Nb and Ti metal dissolve directly into the liquid steel. Vanadium metal alloys into Ferrovanadium first.
		for (OreDictMaterial microalloy : new OreDictMaterial[] {MT.Nb, MT.Ti}) {
			MT.HSLA.addAlloyingRecipe(new OreDictConfigurationComponent(100, OM.stack(MT.Steel, 91*U), OM.stack(MTx.Fe3Si         , 4*U), OM.stack(MTx.LCFM, 4*U), OM.stack(microalloy, U)));
			MT.HSLA.addAlloyingRecipe(new OreDictConfigurationComponent(100, OM.stack(MT.Steel, 79*U), OM.stack(MT.ElectricalSteel, 16*U), OM.stack(MTx.LCFM, 4*U), OM.stack(microalloy, U)));
			MT.HSLA.addAlloyingRecipe(new OreDictConfigurationComponent(100, OM.stack(MT.Steel, 94*U), OM.stack(MTx.SiMn, 5*U), OM.stack(microalloy, U)));
		}

		// Cr-V Steel: Fe96CMn2SiV + 3 FeCr2 + Fe15C3V + Fe -> Fe115C4Cr6V2Mn2Si. The pig iron adds the carbon, the last Fe is rounded into the HSLA.
		MTx.CrVSteel.addAlloyingRecipe(new OreDictConfigurationComponent(126, OM.stack(MT.HSLA, 101*U), OM.stack(MT.PigIron, 14*U)  , OM.stack(MTx.FeCr2, 9*U), OM.stack(MT.VanadiumSteel, 2*U)));
		MTx.CrVSteel.addAlloyingRecipe(new OreDictConfigurationComponent(126, OM.stack(MT.HSLA, 101*U), OM.stack(MT.PigIron, 15*U)  , OM.stack(MTx.FeCr2, 9*U), OM.stack(MT.V            ,   U)));
		MTx.CrVSteel.addAlloyingRecipe(new OreDictConfigurationComponent(126, OM.stack(MT.HSLA, 101*U), OM.stack(MTx.VPigIron, 16*U), OM.stack(MTx.FeCr2, 9*U)));
		MTx.CrVSteel.addAlloyingRecipe(new OreDictConfigurationComponent(126, OM.stack(MT.Steel, 77*U), OM.stack(MTx.VPigIron, 32*U), OM.stack(MTx.FeCr2, 9*U), OM.stack(MTx.LCFM, 4*U), OM.stack(MTx.Fe3Si         , 4*U)));
		MTx.CrVSteel.addAlloyingRecipe(new OreDictConfigurationComponent(126, OM.stack(MT.Steel, 65*U), OM.stack(MTx.VPigIron, 32*U), OM.stack(MTx.FeCr2, 9*U), OM.stack(MTx.LCFM, 4*U), OM.stack(MT.ElectricalSteel, 16*U)));
		MTx.CrVSteel.addAlloyingRecipe(new OreDictConfigurationComponent(126, OM.stack(MT.Steel, 77*U), OM.stack(MTx.VPigIron, 32*U), OM.stack(MTx.FeCr2, 9*U), OM.stack(MTx.HCFM, 5*U), OM.stack(MTx.Fe3Si         , 4*U)));
		MTx.CrVSteel.addAlloyingRecipe(new OreDictConfigurationComponent(126, OM.stack(MT.Steel, 65*U), OM.stack(MTx.VPigIron, 32*U), OM.stack(MTx.FeCr2, 9*U), OM.stack(MTx.HCFM, 5*U), OM.stack(MT.ElectricalSteel, 16*U)));
		MTx.CrVSteel.addAlloyingRecipe(new OreDictConfigurationComponent(126, OM.stack(MT.Steel, 80*U), OM.stack(MTx.VPigIron, 32*U), OM.stack(MTx.FeCr2, 9*U), OM.stack(MTx.SiMn, 5*U)));

		// Other alloys
		MT.YttriumBariumCuprate.addAlloyingRecipe(new OreDictConfigurationComponent(6, OM.stack(MTx.Y2O3, U), OM.stack(MTx.BaO, 2*U), OM.stack(MTx.CuO, 3*U)));

		MTx.BaS.addAlloyingRecipe(new OreDictConfigurationComponent(1, OM.stack(MT.OREMATS.Barite, 3*U), OM.stack(MT.C, U)));
		MTx.SrS.addAlloyingRecipe(new OreDictConfigurationComponent(1, OM.stack(MT.OREMATS.Celestine, 3*U), OM.stack(MT.C, U)));
	}

	private void changePrefixNames() {
		LH.add("oredict." + ingot.dat(MTx.HBI) + ".name", MTx.HBI.getLocal());
	}

	private void addMTEs() {
		OreDictMaterial mat;
		mat = MT.WroughtIron;    MTEx.gt6xMTEReg.add("Blast Furnace Part ("+mat.getLocal()+")", "Multiblock Machines", MTEx.IDs.BFPartIron   .get(), 17101, MultiTileEntityMultiBlockPart.class, mat.mToolQuality, 64, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  6.0F, NBT_RESISTANCE,  6.0F, NBT_TEXTURE, "blastfurnaceparts", NBT_DESIGNS, 1), "hP ", "PF ", "   ", 'P', plate.dat(mat), 'F', MTEx.gt6MTEReg.getItem(18000)); // fire bricks
		MTEx.gt6xMTEReg.add("Blast Furnace ("     +mat.getLocal()+")", "Multiblock Machines", MTEx.IDs.BFIron       .get(), 17101, MultiTileEntityBlastFurnace  .class, mat.mToolQuality, 16, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  6.0F, NBT_RESISTANCE,  6.0F, NBT_TEXTURE, "blastfurnace"     , NBT_DESIGN, MTEx.IDs.BFPartIron .get(), NBT_INPUT, 32, NBT_INPUT_MIN, 8 , NBT_INPUT_MAX, 32, NBT_ENERGY_ACCEPTED, TD.Energy.KU, NBT_RECIPEMAP, RMx.BlastFurnace, NBT_INV_SIDE_AUTO_OUT, SIDE_LEFT, NBT_TANK_SIDE_OUT, SBIT_L|SBIT_R|SBIT_U, NBT_TANK_SIDE_AUTO_OUT, SIDE_TOP, NBT_CHEAP_OVERCLOCKING, true, NBT_NEEDS_IGNITION, true), "ywh", "PRP", "PFP", 'P', pipeSmall.dat(mat), 'R', stickLong.dat(mat), 'F', MTEx.gt6xMTEReg.getItem(MTEx.IDs.BFPartIron.get()));
		mat = MT.Steel;          MTEx.gt6xMTEReg.add("Blast Furnace Part ("+mat.getLocal()+")", "Multiblock Machines", MTEx.IDs.BFPartSteel  .get(), 17101, MultiTileEntityMultiBlockPart.class, mat.mToolQuality, 64, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  6.0F, NBT_RESISTANCE,  6.0F, NBT_TEXTURE, "blastfurnaceparts", NBT_DESIGNS, 1), "hP ", "PF ", "   ", 'P', plate.dat(mat), 'F', MTEx.gt6MTEReg.getItem(18000)); // fire bricks
		MTEx.gt6xMTEReg.add("Blast Furnace ("     +mat.getLocal()+")", "Multiblock Machines", MTEx.IDs.BFSteel      .get(), 17101, MultiTileEntityBlastFurnace  .class, mat.mToolQuality, 16, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  6.0F, NBT_RESISTANCE,  6.0F, NBT_TEXTURE, "blastfurnace"     , NBT_DESIGN, MTEx.IDs.BFPartSteel.get(), NBT_INPUT, 32, NBT_INPUT_MIN, 8 , NBT_INPUT_MAX, 32, NBT_ENERGY_ACCEPTED, TD.Energy.KU, NBT_RECIPEMAP, RMx.BlastFurnace, NBT_INV_SIDE_AUTO_OUT, SIDE_LEFT, NBT_TANK_SIDE_OUT, SBIT_L|SBIT_R|SBIT_U, NBT_TANK_SIDE_AUTO_OUT, SIDE_TOP, NBT_CHEAP_OVERCLOCKING, true, NBT_NEEDS_IGNITION, true), "ywh", "PRP", "PFP", 'P', pipeSmall.dat(mat), 'R', stickLong.dat(mat), 'F', MTEx.gt6xMTEReg.getItem(MTEx.IDs.BFPartSteel.get()));

		mat = MT.Al2O3;          MTEx.gt6xMTEReg.add("Cowper Stove"                           , "Multiblock Machines", MTEx.IDs.CowperStove  .get(), 17101, MultiTileEntityCowperStove   .class, mat.mToolQuality, 16, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  8.0F, NBT_RESISTANCE,  8.0F, NBT_TEXTURE, "cowperstove"      , NBT_INPUT, 32, NBT_INPUT_MIN, 16, NBT_INPUT_MAX, 64, NBT_ENERGY_ACCEPTED, TD.Energy.HU, NBT_RECIPEMAP, RMx.CowperStove, NBT_TANK_SIDE_AUTO_OUT, SIDE_TOP, NBT_PARALLEL, 64, NBT_PARALLEL_DURATION, true), "IPI", "PSP", "wIh", 'I', ingot.dat(mat), 'P', pipeMedium.dat(MT.StainlessSteel), 'S', MTEx.gt6xMTEReg.getItem(MTEx.IDs.AluminaCheckerBricks.get()));

		Class<? extends TileEntity> aClass = MultiTileEntityBasicMachine.class;
		mat = MT.DATA.Heat_T[1]; MTEx.gt6xMTEReg.add("Sintering Oven ("+mat.getLocal()+")"    , "Basic Machines"     , MTEx.IDs.Sintering1   .get(), 20001, aClass                             , mat.mToolQuality, 16, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  6.0F, NBT_RESISTANCE,  6.0F, NBT_INPUT,   32, NBT_TEXTURE, "sinteringoven", NBT_ENERGY_ACCEPTED, TD.Energy.HU, NBT_RECIPEMAP, RMx.Sintering, NBT_INV_SIDE_IN, SBIT_L, NBT_INV_SIDE_AUTO_IN, SIDE_LEFT, NBT_INV_SIDE_OUT, SBIT_R, NBT_INV_SIDE_AUTO_OUT, SIDE_RIGHT, NBT_ENERGY_ACCEPTED_SIDES, SBIT_D)); // recipe in addOverrideRecipes
		mat = MT.DATA.Heat_T[2]; MTEx.gt6xMTEReg.add("Sintering Oven ("+mat.getLocal()+")"    , "Basic Machines"     , MTEx.IDs.Sintering2   .get(), 20001, aClass                             , mat.mToolQuality, 16, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  4.0F, NBT_RESISTANCE,  4.0F, NBT_INPUT,  128, NBT_TEXTURE, "sinteringoven", NBT_ENERGY_ACCEPTED, TD.Energy.HU, NBT_RECIPEMAP, RMx.Sintering, NBT_INV_SIDE_IN, SBIT_L, NBT_INV_SIDE_AUTO_IN, SIDE_LEFT, NBT_INV_SIDE_OUT, SBIT_R, NBT_INV_SIDE_AUTO_OUT, SIDE_RIGHT, NBT_ENERGY_ACCEPTED_SIDES, SBIT_D), "wPh", "PMP", "BCB", 'M', casingMachineDouble.dat(mat), 'C', plateTriple   .dat(ANY.Cu), 'P', plateTriple.dat(MT.Ta     ), 'B', Blocks.brick_block);
		mat = MT.DATA.Heat_T[3]; MTEx.gt6xMTEReg.add("Sintering Oven ("+mat.getLocal()+")"    , "Basic Machines"     , MTEx.IDs.Sintering3   .get(), 20001, aClass                             , mat.mToolQuality, 16, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  9.0F, NBT_RESISTANCE,  9.0F, NBT_INPUT,  512, NBT_TEXTURE, "sinteringoven", NBT_ENERGY_ACCEPTED, TD.Energy.HU, NBT_RECIPEMAP, RMx.Sintering, NBT_INV_SIDE_IN, SBIT_L, NBT_INV_SIDE_AUTO_IN, SIDE_LEFT, NBT_INV_SIDE_OUT, SBIT_R, NBT_INV_SIDE_AUTO_OUT, SIDE_RIGHT, NBT_ENERGY_ACCEPTED_SIDES, SBIT_D), "wPh", "PMP", "BCB", 'M', casingMachineDouble.dat(mat), 'C', plateQuadruple.dat(ANY.Cu), 'P', plateTriple.dat(MT.W      ), 'B', Blocks.brick_block);
		mat = MT.DATA.Heat_T[4]; MTEx.gt6xMTEReg.add("Sintering Oven ("+mat.getLocal()+")"    , "Basic Machines"     , MTEx.IDs.Sintering4   .get(), 20001, aClass                             , mat.mToolQuality, 16, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS, 12.5F, NBT_RESISTANCE, 12.5F, NBT_INPUT, 2048, NBT_TEXTURE, "sinteringoven", NBT_ENERGY_ACCEPTED, TD.Energy.HU, NBT_RECIPEMAP, RMx.Sintering, NBT_INV_SIDE_IN, SBIT_L, NBT_INV_SIDE_AUTO_IN, SIDE_LEFT, NBT_INV_SIDE_OUT, SBIT_R, NBT_INV_SIDE_AUTO_OUT, SIDE_RIGHT, NBT_ENERGY_ACCEPTED_SIDES, SBIT_D), "wPh", "PMP", "BCB", 'M', casingMachineDouble.dat(mat), 'C', plateQuintuple.dat(ANY.Cu), 'P', plateTriple.dat(MT.Ta4HfC5), 'B', Blocks.brick_block);

		mat = MT.SiC;            MTEx.gt6xMTEReg.add("Shaft Furnace"                          , "Multiblock Machines", MTEx.IDs.ShaftFurnace .get(), 17101, MultiTileEntityShaftFurnace  .class, mat.mToolQuality, 16, MTEx.StoneBlock  , UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  6.0F, NBT_RESISTANCE,  6.0F, NBT_TEXTURE, "shaftfurnace"     , NBT_INPUT, 64 , NBT_INPUT_MIN, 64 , NBT_INPUT_MAX, 1024 , NBT_ENERGY_ACCEPTED, TD.Energy.HU, NBT_RECIPEMAP, RMx.DirectReduction, NBT_TANK_SIDE_AUTO_OUT, SIDE_TOP, NBT_CHEAP_OVERCLOCKING, true), "IPI", "PSP", "wIh", 'I', plate.dat(mat), 'P', pipeMedium.dat(MT.StainlessSteel), 'S', MTEx.gt6xMTEReg.getItem(MTEx.IDs.SiCBricks.get()));

		mat = MT.Graphite;       MTEx.gt6xMTEReg.add("Graphite Electrodes"                    , "Multiblock Machines", MTEx.IDs.EAFElectrodes.get(), 17101, MultiTileEntityMultiBlockPart.class, mat.mToolQuality, 64, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  8.0F, NBT_RESISTANCE,  8.0F, NBT_TEXTURE, "eafelectrodes"    , NBT_DESIGNS, 1), " h ", "RRR", "   ", 'R', stick.dat(mat));

		mat = MTx.MgOC;          MTEx.gt6xMTEReg.add("Electric Arc Furnace"                   , "Multiblock Machines", MTEx.IDs.EAF          .get(), 17101, MultiTileEntityEAF           .class, mat.mToolQuality, 16, MTEx.StoneBlock  , UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  8.0F, NBT_RESISTANCE,  8.0F,                                   NBT_INPUT, 512, NBT_INPUT_MIN, 512, NBT_INPUT_MAX, 16384, NBT_ENERGY_ACCEPTED, TD.Energy.EU, NBT_RECIPEMAP, RMx.EAF.fakeRecipes, NBT_TANK_SIDE_AUTO_OUT, SIDE_TOP, NBT_CHEAP_OVERCLOCKING, true, NBT_GASPROOF, true, NBT_ACIDPROOF, true), "TGW", "CSC", "PhP", 'C', OD_CIRCUITS[3], 'P', Blocks.piston, 'S', MTEx.gt6xMTEReg.getItem(MTEx.IDs.MgOCWall.get()), 'T', MTEx.gt6MTEReg.getItem(31000), 'G', MultiItemsElectronics.SCREEN_NAMES[0], 'W', MTEx.gt6MTEReg.getItem(31012));

		mat = MT.Steel;          MTEx.gt6xMTEReg.add("Steel-lined MgO-C Wall"                 , "Multiblock Machines", MTEx.IDs.BOFWall      .get(), 17101, MultiTileEntityMultiBlockPart.class, mat.mToolQuality, 64, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS, 12.0F, NBT_RESISTANCE, 12.0F, NBT_TEXTURE, "blastfurnaceparts", NBT_DESIGNS, 3), "hP ", "PF ", "   ", 'P', plate.dat(mat), 'F', MTEx.gt6xMTEReg.getItem(MTEx.IDs.MgOCWall.get()));
		MTEx.gt6xMTEReg.add("Basic Oxygen Furnace"                   , "Multiblock Machines", MTEx.IDs.BOF          .get(), 17101, MultiTileEntityBOF           .class, mat.mToolQuality, 16, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS, 12.0F, NBT_RESISTANCE, 12.0F,                                   NBT_INPUT,  32, NBT_INPUT_MIN,  1, NBT_INPUT_MAX, 1024 , NBT_ENERGY_ACCEPTED, TD.Energy.HU, NBT_RECIPEMAP, RMx.BOF.fakeRecipes, NBT_INV_SIDE_AUTO_OUT, SIDE_LEFT, NBT_CHEAP_OVERCLOCKING, true, NBT_GASPROOF, true, NBT_ACIDPROOF, true, NBT_TEMPERATURE+".max", MTx.MgOC.mMeltingPoint), "P P", "U U", "hWw", 'P', plate.dat(mat), 'W', MTEx.gt6xMTEReg.getItem(MTEx.IDs.BOFWall.get()), 'U', pipeMedium.dat(mat));
		mat = MT.StainlessSteel; MTEx.gt6xMTEReg.add("Oxygen Lance"                           , "Multiblock Machines", MTEx.IDs.BOFLance     .get(), 17101, MultiTileEntityMultiBlockPart.class, mat.mToolQuality, 64, MTEx.MachineBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS,  8.0F, NBT_RESISTANCE,  8.0F, NBT_TEXTURE, "blastfurnaceparts", NBT_DESIGNS, 2), " S ", "wP ", " P ", 'P', pipeTiny.dat(mat), 'S', plate.dat(mat));

		// Vanadiumsteel is Ferrovanadium now, which is too brittle for these
		MultiTileEntityPipeFluid.addFluidPipes(MTEx.IDs.PipesCrVSteel.get(), 26142, 400, true, false, false, false, true, false, true, true, MTEx.gt6xMTEReg, MTEx.MachineBlock, MultiTileEntityPipeFluid.class, MTx.CrVSteel);
		mat = MTx.CrVSteel;      MTEx.gt6xMTEReg.add(mat.getLocal()+" Anvil"                  , "Misc Tool Blocks"   , MTEx.IDs.AnvilCrVSteel.get(), 32720, MultiTileEntityAnvil         .class, 0                , 16, MTEx.UtilMetalBlock, UT.NBT.make(NBT_MATERIAL, mat, NBT_HARDNESS, 1.0F, NBT_RESISTANCE, 6.0F, NBT_DURABILITY, 70000000L), "III", "hI ", "III", 'I', ingot.dat(mat));
		MTEx.disableGT6FluidPipes(26740, MT.VanadiumSteel);
		MTEx.disableGT6MTE((short) 32037);

		// Allow to run BOF recipes in EAF
		RMx.BOF.fakeRecipes.mRecipeMachineList.addAll(RMx.EAF.fakeRecipes.mRecipeMachineList);
	}

	private static void mix(String aInput1, int aIn1Amount, String aInput2, int aIn2Amount, String aOutput, int aOutAmount) {
		RM.Mixer.addRecipe1(T, 16, Math.max(aOutAmount, aIn1Amount+aIn2Amount), ST.tag(2), FL.array(FL.make_(aInput1, aIn1Amount), FL.make_(aInput2, aIn2Amount)), FL.make_(aOutput, aOutAmount), ZL_IS);
	}
	private static void mix(String aInput1, int aIn1Amount, String aInput2, int aIn2Amount, String aInput3, int aIn3Amount, String aOutput, int aOutAmount) {
		RM.Mixer.addRecipe1(T, 16, Math.max(aOutAmount, aIn1Amount+aIn2Amount+aIn3Amount), ST.tag(3), FL.array(FL.make_(aInput1, aIn1Amount), FL.make_(aInput2, aIn2Amount), FL.make_(aInput3, aIn3Amount)), FL.make_(aOutput, aOutAmount), ZL_IS);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static final ICondition<OreDictMaterial>
			lowHeatSintering = new ICondition.And(ANTIMATTER.NOT, EXTRUDER, OreDictMaterialCondition.meltmax(3300), fullforge()),
			highHeatSintering = new ICondition.And(ANTIMATTER.NOT, EXTRUDER, OreDictMaterialCondition.meltmin(3300), fullforge());

	private void addRecipes() {
		addAllBlastFurnaceRecipes();
		addConverterRecipes();
		addChemicalRefinementRecipes();
		addMiscSinteringRecipes();
		addDRIRecipes();
		addMetallothermicReductionRecipes();
		addFerromanganeseRecipes();
		addFerrotungstenRecipes();
		addHighSpeedSteelRecipes();
		addMiscEAFRecipes();

		// Wrought Iron
		RM.Anvil.addRecipe2(false, 64, 192, scrapGt.mat(MTx.SpongeIron, 9), scrapGt.mat(MTx.SpongeIron, 9), ingot.mat(MT.WroughtIron, 1), scrapGt.mat(MTx.FerrousSlag, 8));

		// mixing from/to molten ferrochrome and steel
		for (String iron : new String[] {"molten.iron", "molten.wroughtiron", "molten.meteoriciron", "molten.steel"}) {
			mix(iron, 1, "molten.gold", 1, "molten.angmallen", 2);
			mix(iron, 1, "molten.tin", 1,"molten.tinalloy", 2);
			mix(iron, 2, "molten.nickel", 1, "molten.invar", 3);
			mix(iron, 1, "molten.chromium", 2, "molten.ferrochrome", 3);
			mix(iron, 1, "molten.chromium", 1, "molten.aluminium" , 1, "molten.kanthal", 3);
			mix(iron, 1, "molten.ferrochrome", 3, "molten.aluminium" , 2, "molten.kanthal", 6);
		}

	}

	private void addDRIRecipes() {
		// DRI and Fe3C
		RMx.DirectReduction.addRecipe2(true, 64, 64, ST.tag(0), dust.mat(MT.Fe2O3, 5), FL.array(MT.CO .gas(8  * 2 * U25 , true), MT.H.gas(73  * 2 * U25 , true)), FL.array(MT.H2O.liquid(73  * 3 * U25 , false)), dust.mat(MTx.SpongeIron, 3));
		RMx.DirectReduction.addRecipe2(true, 64, 64, ST.tag(1), dust.mat(MT.Fe2O3, 5), FL.array(MT.CO .gas(81 * 2 * U100, true), MT.H.gas(243 * 2 * U100, true)), FL.array(MT.H2O.liquid(243 * 3 * U100, false), MT.CO2.gas(49 * 3 * U100, false)), dust.mat(MTx.SpongeIron, 3));
		RMx.DirectReduction.addRecipe2(true, 64, 64, ST.tag(2), dust.mat(MT.Fe2O3, 5), FL.array(MT.CO .gas(81 * 2 * U50 , true), MT.H.gas(81  * 2 * U50 , true)), FL.array(MT.H2O.liquid(81  * 3 * U50 , false), MT.CO2.gas(65 * 3 * U50 , false)), dust.mat(MTx.SpongeIron, 3));
		RMx.DirectReduction.addRecipe2(true, 64, 32, ST.tag(3), dust.mat(MT.Fe2O3, 5), FL.array(MT.CH4.gas(8  *     U15 , true), MT.H.gas(23  * 2 * U15 , true)), FL.array(MT.H2O.liquid(39  * 3 * U15 , false)), dust.mat(MTx.ImpureCementite, 3));

		RMx.DirectReduction.addRecipe2(true, 64, 64, ST.tag(0), dust.mat(MTx.FeO , 4), FL.array(MT.CO .gas(8  * 2 * U25 , true), MT.H.gas(48  * 2 * U25 , true)), FL.array(MT.H2O.liquid(63  * 3 * U25 , false)), dust.mat(MTx.SpongeIron, 3));
		RMx.DirectReduction.addRecipe2(true, 64, 64, ST.tag(1), dust.mat(MTx.FeO , 4), FL.array(MT.CO .gas(14 * 2 * U25 , true), MT.H.gas(42  * 2 * U25 , true)), FL.array(MT.H2O.liquid(42  * 3 * U25 , false), MT.CO2.gas(6  * 3 * U25 , false)), dust.mat(MTx.SpongeIron, 3));
		RMx.DirectReduction.addRecipe2(true, 64, 64, ST.tag(2), dust.mat(MTx.FeO , 4), FL.array(MT.CO .gas(28 * 2 * U25 , true), MT.H.gas(28  * 2 * U25 , true)), FL.array(MT.H2O.liquid(28  * 3 * U25 , false), MT.CO2.gas(20 * 3 * U25 , false)), dust.mat(MTx.SpongeIron, 3));
		RMx.DirectReduction.addRecipe2(true, 64, 32, ST.tag(3), dust.mat(MTx.FeO , 4), FL.array(MT.CH4.gas(8  *     U15 , true), MT.H.gas(8   * 2 * U15 , true)), FL.array(MT.H2O.liquid(24  * 3 * U15 , false)), dust.mat(MTx.ImpureCementite, 3));

		for(OreDictMaterial limonite : new OreDictMaterial[] {MT.OREMATS.BrownLimonite, MT.OREMATS.YellowLimonite }) {
			RMx.DirectReduction.addRecipe2(true, 64, 96, ST.tag(0), dust.mat(limonite, 8), FL.array(MT.CO .gas(8  * 2 * U25 , true), MT.H.gas(73  * 2 * U25 , true)), FL.array(MT.H2O.liquid(73  * 3 * U25  + 3 * U, false)), dust.mat(MTx.SpongeIron, 3));
			RMx.DirectReduction.addRecipe2(true, 64, 96, ST.tag(1), dust.mat(limonite, 8), FL.array(MT.CO .gas(81 * 2 * U100, true), MT.H.gas(243 * 2 * U100, true)), FL.array(MT.H2O.liquid(243 * 3 * U100 + 3 * U, false), MT.CO2.gas(49 * 3 * U100, false)), dust.mat(MTx.SpongeIron, 3));
			RMx.DirectReduction.addRecipe2(true, 64, 96, ST.tag(2), dust.mat(limonite, 8), FL.array(MT.CO .gas(81 * 2 * U50 , true), MT.H.gas(81  * 2 * U50 , true)), FL.array(MT.H2O.liquid(81  * 3 * U50  + 3 * U, false), MT.CO2.gas(65 * 3 * U50 , false)), dust.mat(MTx.SpongeIron, 3));
			RMx.DirectReduction.addRecipe2(true, 64, 48, ST.tag(3), dust.mat(limonite, 8), FL.array(MT.CH4.gas(8  *     U15 , true), MT.H.gas(23  * 2 * U15 , true)), FL.array(MT.H2O.liquid(39  * 3 * U15  + 3 * U, false)), dust.mat(MTx.ImpureCementite, 3));
		}

		RMx.DirectReduction.addRecipe2(true, 64, 64*3, ST.tag(0), dust.mat(MT.OREMATS.Magnetite, 14), FL.array(MT.CO .gas(24  * 2 * U25 , true), MT.H.gas(254 * 2 * U25 , true)), FL.array(MT.H2O.liquid(254 * 3 * U25 , false)), dust.mat(MTx.SpongeIron, 9));
		RMx.DirectReduction.addRecipe2(true, 64, 64*3, ST.tag(1), dust.mat(MT.OREMATS.Magnetite, 14), FL.array(MT.CO .gas(218 * 2 * U100, true), MT.H.gas(654 * 2 * U100, true)), FL.array(MT.H2O.liquid(654 * 3 * U100, false), MT.CO2.gas(122 * 3 * U100, false)), dust.mat(MTx.SpongeIron, 9));
		RMx.DirectReduction.addRecipe2(true, 64, 64*3, ST.tag(2), dust.mat(MT.OREMATS.Magnetite, 14), FL.array(MT.CO .gas(218 * 2 * U50 , true), MT.H.gas(218 * 2 * U50 , true)), FL.array(MT.H2O.liquid(218 * 3 * U50 , false), MT.CO2.gas(170 * 3 * U50 , false)), dust.mat(MTx.SpongeIron, 9));
		RMx.DirectReduction.addRecipe2(true, 64, 32*3, ST.tag(3), dust.mat(MT.OREMATS.Magnetite, 14), FL.array(MT.CH4.gas(8   *     U5  , true), MT.H.gas(18  * 2 * U5  , true)), FL.array(MT.H2O.liquid(34  * 3 * U5  , false)), dust.mat(MTx.ImpureCementite, 9));

		// Misc direct reduction
		RMx.DirectReduction.addRecipe1(true, 16, 64 , dust.mat(MTx.PbO  , 1), MT.H.gas(2*U, true), MT.H2O.liquid(3*U, false), dust.mat(MT.Pb, 1));
		RMx.DirectReduction.addRecipe1(true, 16, 64 , dust.mat(MT .MnO2 , 1), MT.H.gas(2*U, true), MT.H2O.liquid(3*U, false), dust.mat(MTx.MnO, 1));
		RMx.DirectReduction.addRecipe1(true, 16, 64 , dust.mat(MTx.GeO2 , 3), MT.H.gas(4*U, true), MT.H2O.liquid(6*U, false), dust.mat(MT.Ge, 1));
		RMx.DirectReduction.addRecipe1(true, 16, 128, dust.mat(MTx.In2O3, 5), MT.H.gas(6*U, true), MT.H2O.liquid(9*U, false), dust.mat(MT.In, 2));
		RMx.DirectReduction.addRecipe1(true, 16, 128, dust.mat(MTx.Sb2O3, 5), MT.H.gas(6*U, true), MT.H2O.liquid(9*U, false), dust.mat(MT.Sb, 2));
		RMx.DirectReduction.addRecipe1(true, 16, 128, dust.mat(MTx.Bi2O3, 5), MT.H.gas(6*U, true), MT.H2O.liquid(9*U, false), dust.mat(MT.Bi, 2));
		RMx.DirectReduction.addRecipe1(true, 16, 128, dust.mat(MTx.BiCl3, 4), MT.H.gas(3*U, true), MT.HCl.gas   (6*U, false), dust.mat(MT.Bi, 1));
		RMx.DirectReduction.addRecipe1(true, 16, 64 , dust.mat(MT.WO3   , 4), MT.H.gas(6*U, true), MT.H2O.liquid(9*U, false), dust.mat(MT.W , 1));
		RMx.DirectReduction.addRecipe1(true, 16, 64 , dust.mat(MTx.MoO3 , 4), MT.H.gas(6*U, true), MT.H2O.liquid(9*U, false), dust.mat(MT.Mo, 1));
		RMx.DirectReduction.addRecipe1(true, 16, 128, dust.mat(MTx.HgO  , 2), MT.H.gas(2*U, true), FL.array(MT.H2O.liquid(3*U, false), MT.Hg.liquid(U, false)));
		RMx.DirectReduction.addRecipe1(true, 16, 128, dust.mat(MTx.CdO  , 2), MT.H.gas(2*U, true), MT.H2O.liquid(3*U, false), dust.mat(MT.Cd, 1));
		RMx.DirectReduction.addRecipe1(true, 16, 128, dust.mat(MTx.CoO  , 2), MT.H.gas(2*U, true), MT.H2O.liquid(3*U, false), dust.mat(MT.Co, 1));
		RMx.DirectReduction.addRecipe1(true, 16, 128, dust.mat(MTx.Co3O4, 7), MT.H.gas(8*U, true), MT.H2O.liquid(12*U, false), dust.mat(MT.Co, 3));
		RMx.DirectReduction.addRecipe1(true, 16, 128, dust.mat(MT.OREMATS.Garnierite, 1), MT.H.gas(2*U, true), MT.H2O.liquid(3*U, false), dust.mat(MT.Ni, 1));
		RMx.DirectReduction.addRecipe1(true, 16, 128, dust.mat(MT.OREMATS.Cassiterite, 1), MT.H.gas(4*U, true), MT.H2O.liquid(6*U, false), dust.mat(MT.Sn, 1));
		RMx.DirectReduction.addRecipe1(true, 16, 64 , dust.mat(MTx.NH4ReO4, 6), FL.array(MT.H.gas(7*U, true)), FL.array(MT.H2O.liquid(12*U, false), MT.NH3.gas(U, false)), dust.mat(MT.Re, 1));

		// HBI
		RM.Compressor.addRecipe1(true, 16, 32, dust.mat(MTx.SpongeIron, 1), ingot.mat(MTx.HBI, 1));
	}

	private void addHighSpeedSteelRecipes() {
		final OreDictMaterial HSS = MT.TungstenSteel;

		// HSS is Cr-V Steel (Fe115C4Cr6V2Mn2Si) + 9 FeW = 18 wt% W. If the Cr-V Steel ingredients are in the EAF instead, they alloy into it first.
		RMx.EAF.addRecipe(0, OMx.stacks(MTx.CrVSteel, 7 *U, MTx.FeW, U), HSS.mMeltingPoint, OM.stack(HSS, 8*U));
		RMx.EAF.addRecipe(0, OMx.stacks(HSS         , 17*U, MT.Mo  , U), MTx.HSSM.mMeltingPoint, OM.stack(MTx.HSSM, 18*U));
		RMx.EAF.addRecipe(0, OMx.stacks(MTx.HSSM    , 17*U, MT.Co  , U), MT.HSSE.mMeltingPoint, OM.stack(MT.HSSE, 18*U));
		RMx.EAF.addRecipe(0, OMx.stacks(MT.HSSE     , 8 *U, MT.Ta4HfC5, U), MTx.HSSTHC.mMeltingPoint, OM.stack(MTx.HSSTHC, 9*U));

		// Ground and rolled HSS-M
		RM.Lathe.addRecipe1(true, 16, 256, stickLong.mat(MTx.HSSM, 1), stick.mat(MT.HSSG, 1), dustSmall.mat(MTx.HSSM, 2));
		RM.RollingMill.addRecipe1(true, 16, 256, stickLong.mat(MTx.HSSM, 1), plate.mat(MTx.HSSR, 1));

		// Reinforced with superhard (Os,Ir)B2
		RMx.Sintering.addRecipeX(true, 96, 2048, ST.array(ST.tag(3), dust.mat(MT.HSSE, 15), dust.mat(MT.Osmiridium, 1), dust.mat(MT.B, 2)), ingot.mat(MT.HSSS, 18));

		// Sputtered with TiN. The LV Drill is made of a rod and a screw instead of a tool head.
		if (Gt6xMod.isEnabled(Electronics.class)) {
			ICondition<OreDictPrefix> coatable = prefix -> prefix == stick || prefix == screw || (prefix.contains(TOOL_HEAD) && !prefix.contains(NEEDS_SHARPENING));
			RMx.VacuumChamber.add(new RecipeMapHandlerMaterial(MTx.HSSM, MT.N.gas(U20, true), 64, 256, NF, MTx.HSSTiN, dustTiny.mat(MT.Ti, 1), true, coatable));
		}
	}

	private void addMiscEAFRecipes() {
		// EAF steelmaking
		RMx.EAF.addRecipe(0, 15, OMx.stacks(MTx.ImpureCementite, 75*U, MT.O, U*15, MTx.CaO  , U*10, MTx.MgO             , U*4), MTx.FerrousSlag.mMeltingPoint, OM.stack(MT.Steel, 45*U), OM.stack(MTx.DRISlag, 40*U), OM.stack(MT.CO, 53*U2));
		RMx.EAF.addRecipe(0, 15, OMx.stacks(MTx.ImpureCementite, 75*U, MT.O, U*15, MTx.CaO  , U*6 , MTx.CalcinedDolomite, U*8), MTx.FerrousSlag.mMeltingPoint, OM.stack(MT.Steel, 45*U), OM.stack(MTx.DRISlag, 40*U), OM.stack(MT.CO, 53*U2));
		RMx.EAF.addRecipe(0, 10, OMx.stacks(MTx.SpongeIron     , 75*U, MT.O, U*10, MTx.CaO  , U*10, MTx.MgO             , U*4), MTx.FerrousSlag.mMeltingPoint, OM.stack(MT.Steel, 45*U), OM.stack(MTx.DRISlag, 40*U), OM.stack(MT.CO, 8*2*U));
		RMx.EAF.addRecipe(0, 10, OMx.stacks(MTx.SpongeIron     , 75*U, MT.O, U*10, MTx.CaO  , U*6 , MTx.CalcinedDolomite, U*8), MTx.FerrousSlag.mMeltingPoint, OM.stack(MT.Steel, 45*U), OM.stack(MTx.DRISlag, 40*U), OM.stack(MT.CO, 8*2*U));

		// Metallurgical silicon in EAF. SiC also forms from SiO2 + C at lower temperatures (see Ceramics SSS recipe) and is reduced by SiO2 at higher temperatures.
		RMx.EAF.addRecipe(0, OMx.stacks(MT.SiO2, 3*U, MT.C  , 2*U), 2000+C, OM.stack(MT.Si,   U), OM.stack(MT.CO, 2*2*U)); // SiO2 + 2 C -> Si + 2 CO
		RMx.EAF.addRecipe(0, OMx.stacks(MT.SiO2, 3*U, MT.SiC, 4*U), 2000+C, OM.stack(MT.Si, 3*U), OM.stack(MT.CO, 2*2*U)); // SiO2 + 2 SiC -> 3 Si + 2 CO

		// Pure phosphorus production in EAF
		RMx.EAF.addRecipe(0, OMx.stacks(MT.Apatite, 2*3*U, MT.SiO2, 9*U, MT.C, 5*U), 1850, OM.stack(MTx.Slag, 3*5*U), OM.stack(MT.CaCl2, U), OM.stack(MTx.P_CO_Gas, 12*U));
		RMx.EAF.addRecipe(0, OMx.stacks(MTx.Hydroxyapatite, 4*U, MT.SiO2, 6*U, MT.C, 3*U), 1850, OM.stack(MTx.Slag, 10*U), OM.stack(MTx.P_CO_Gas, 36*U5));
		RMx.EAF.addRecipe(0, OMx.stacks(MT.Phosphorite, 2*3*U, MT.SiO2, 9*U, MT.C, 5*U), 1850, OM.stack(MTx.Slag, 3*5*U), OM.stack(MT.CaF2, U), OM.stack(MTx.P_CO_Gas, 12*U));
		for (OreDictMaterial phosphorus : new OreDictMaterial[] { MT.Phosphorus, MT.PhosphorusBlue, MT.PhosphorusRed, MT.PhosphorusWhite}) {
			RMx.EAF.addRecipe(0, OMx.stacks(phosphorus, 13*U, MT.SiO2, 3*3*U, MT.C, 5*U), 1850, OM.stack(MTx.Slag, 3*5*U), OM.stack(MTx.P_CO_Gas, 12*U));
		}
		RMx.EAF.addRecipe(0, OMx.stacks(MTx.P2O5, 7*U, MT.C, 5*U), 1850, OM.stack(MTx.P_CO_Gas, 12*U));

		// TMS-196
		RMx.EAF.addRecipe(0, OMx.stacks(MT.Ni, 42*U, MT.Cr      , 4 *U, MT.Al, 8*U, MT.Co, 4*U, MT.Ru, 2*U, MT.Ta, U, MT .Mo       , U  , MT.W, U, MT.Re, U), MTx.TMS196.mMeltingPoint, OM.stack(MTx.TMS196, 64*U));
		RMx.EAF.addRecipe(0, OMx.stacks(MT.Ni, 26*U, MT.Nichrome, 20*U, MT.Al, 8*U, MT.Co, 4*U, MT.Ru, 2*U, MT.Ta, U, MT .Mo       , U  , MT.W, U, MT.Re, U), MTx.TMS196.mMeltingPoint, OM.stack(MTx.TMS196, 64*U));
		RMx.EAF.addRecipe(0, OMx.stacks(MT.Ni, 29*U, MT.Nichrome, 10*U, MT.Al, 8*U, MT.Co, 3*U, MT.Ru, 2*U, MT.Ta, U, MTx.Hastelloy, 9*U, MT.W, U, MT.Re, U), MTx.TMS196.mMeltingPoint, OM.stack(MTx.TMS196, 64*U));
	}

	private static final OreDictMaterial[] CALCITE_FLUXES = {MT.CaCO3, MT.STONES.Limestone, MT.Chalk};

	private void addAllBlastFurnaceRecipes() {
		OreDictMaterialStack[][] smeltOxides = new OreDictMaterialStack[][] {
				{new OreDictMaterialStack(MT.Fe2O3, 5), new OreDictMaterialStack(MT.PigIron, 2)},
				{new OreDictMaterialStack(MT.OREMATS.Magnetite, 7), new OreDictMaterialStack(MT.PigIron, 3)},
				{new OreDictMaterialStack(MT.OREMATS.Ferrovanadium, 7), new OreDictMaterialStack(MTx.VPigIron, 3)},
				{new OreDictMaterialStack(MTx.FeO, 2), new OreDictMaterialStack(MT.PigIron, 1)},
				{new OreDictMaterialStack(MT.OREMATS.Chromite, 7), new OreDictMaterialStack(MTx.FeCr2, 3)},
				{new OreDictMaterialStack(MT.OREMATS.Garnierite, 1), new OreDictMaterialStack(MT.Ni, 1)},
				{new OreDictMaterialStack(MT.OREMATS.Cassiterite, 1), new OreDictMaterialStack(MT.Sn, 1)},
				{new OreDictMaterialStack(MT.OREMATS.Malachite, 5), new OreDictMaterialStack(MT.Cu, 1)},
				{new OreDictMaterialStack(MTx.PbO, 1), new OreDictMaterialStack(MT.Pb, 1)},
				{new OreDictMaterialStack(MTx.CoO, 2), new OreDictMaterialStack(MT.Co, 1)},
				{new OreDictMaterialStack(MTx.Co3O4, 7), new OreDictMaterialStack(MT.Co, 3)},
				{new OreDictMaterialStack(MTx.Sb2O3, 5), new OreDictMaterialStack(MT.Sb, 2)}
		};

		RMx.CowperStove.addRecipe0(false, 16, 128, FL.Air.make(1000), MTx.HotBlast.gas(U, true), ZL_IS);

		// reduction stops around 1:1 CO/CO2 ratio, which we assume is the molar ratio inside blast furnace gas.
		// This means the optimal reaction (sinter + hot blast) becomes close to 2 MO + 2 C + O -> M + CO + CO2 (i.e. 1 coal per oxygen atom in the ore). M can be any (fractional) amount of metal atoms.
		// Practical BFs use at least some coal in the sinter + some coal directly in the BF, so one more coal unit will always be used.
		// Not using hot blast should multiply this amount by 2. Not using sinters should add 1 coal (or 2 if cold air)
		// For example, for a low oxide user such as FeO, least optimal to optimal usage will be 4 - 3 - 3 - 2, compared to 8 - 7 - 5 - 4 for Fe2O3.
		// for a high oxide such as SnO2 it will be 6 - 5 - 4 - 3. for a large one like FeCr2O4 10 - 9 - 6 - 5.
		// Each 1 C is turned into 5 BF gas.

		// Each recipe is scaled by mult so that it produces an even amount of metal. Every 2 metal produced uses 1 flux and produces 1 slag.
		for (OreDictMaterialStack[] stacks : smeltOxides) {
			long mult = stacks[1].mAmount % 2 == 0 ? 1 : 2;
			addBlastFurnaceRecipes(stacks[0].mMaterial, stacks[0].mAmount * mult, true, true, CALCITE_FLUXES, stacks[1].mAmount * mult / 2, MTx.Slag, oxygenCount(stacks[0].mMaterial) * mult, mult, stacks[1].mMaterial.liquid(stacks[1].mAmount * mult * U, false));
		}

		// Limonite dust to Hematite sinters
		final long limoniteOxygen = oxygenCount(MT.Fe2O3);
		for (ItemStack coalDust : ST.array(dust.mat(MT.PetCoke, 1), dust.mat(MT.CoalCoke, 1), dust.mat(MT.LigniteCoke, 3), dust.mat(MT.Charcoal, 2), dust.mat(MT.C, 1))) {
			for (OreDictMaterial flux : CALCITE_FLUXES) {
				// 8 limonite -> 5 Fe2O3 (water is driven off)
				for (OreDictMaterial limonite : new OreDictMaterial[] {MT.OREMATS.YellowLimonite, MT.OREMATS.BrownLimonite}) {
					RMx.Sintering.addRecipeX(true, 16, 32, ST.array(ST.tag(3), dust.mat(limonite, 8), ST.mul(limoniteOxygen, coalDust), dust.mat(flux, 1)), sinter.mat(MT.Fe2O3, 5));
				}
			}
		}

		// ZnO ores and sinters: 2 ZnO -> 1 Zn, doubled to get an even amount of metal. Zn goes into the off gas (7 Zn-rich BF gas = 1 Zn + 6 BF gas) and produces different slag.
		final long znMult = 2, znOxygen = oxygenCount(MTx.ZnO);
		addBlastFurnaceRecipes(MTx.ZnO, 2 * znMult, true, true, CALCITE_FLUXES, 1, MTx.ZnSlag, znOxygen * znMult, znMult, MTx.ZnCdVapour.gas(znMult * U, false));

		// Mineral sands (sinters only): 10 sand = 7 magnetite (-> 3 Fe) + 3 gangue, doubled to get an even amount of metal. The gangue needs extra flux, so 6 flux/slag per 10 sand.
		final long sandMult = 2, sandSlag = 6 * sandMult, sandOxygen = oxygenCount(MT.OREMATS.Magnetite);
		for (OreDictMaterial[] mineralSand : mineralSands()) {
			addBlastFurnaceRecipes(mineralSand[0], 10 * sandMult, false, true, CALCITE_FLUXES, sandSlag, MTx.Slag, sandOxygen * sandMult, sandMult, MT.PigIron.liquid(3 * sandMult * U, false));
		}

		// Low-grade ferrosilicon: silica replaces calcite as flux and is co-reduced with the iron ore (SiO2 + 2 C -> Si + 2 CO), so no slag forms.
		// Scaled so that the recipe produces a whole number of Fe3Si (3 Fe : 1 Si). The O from SiO2 costs coal at the same rate as the ore's O.
		// Silica-fluxed sinters are separate materials containing the ore and SiO2 in that ratio. Elemental Si is made in the EAF instead.
		Map<OreDictMaterial, OreDictMaterial> siliceousSinters = new HashMap<>();
		siliceousSinters.put(MT.Fe2O3, MTx.SiliceousHematite);
		siliceousSinters.put(MT.OREMATS.Magnetite, MTx.SiliceousMagnetite);
		siliceousSinters.put(MTx.FeO, MTx.SiliceousWuestite);
		final long siOxygen = oxygenCount(MT.SiO2);

		for (OreDictMaterialStack[] stacks : smeltOxides) {
			OreDictMaterial siliceous = siliceousSinters.get(stacks[0].mMaterial);
			if (siliceous == null) continue;
			long mult = stacks[1].mAmount % 3 == 0 ? 1 : 3;
			long siCount = stacks[1].mAmount * mult / 3;
			long oreAmount = stacks[0].mAmount * mult;
			long sinterAmount = oreAmount + 3 * siCount;
			long totalOxygen = oxygenCount(stacks[0].mMaterial) * mult + siOxygen * siCount;
			FluidStack fe3si = MTx.Fe3Si.liquid(4 * siCount * U, false);

			for (ItemStack coalDust : ST.array(dust.mat(MT.PetCoke, 1), dust.mat(MT.CoalCoke, 1), dust.mat(MT.LigniteCoke, 3), dust.mat(MT.Charcoal, 2), dust.mat(MT.C, 1))) {
				RMx.Sintering.addRecipeX(true, 16, 32 * mult, ST.array(ST.tag(3), dust.mat(stacks[0].mMaterial, oreAmount), ST.mul(totalOxygen, coalDust), dust.mat(MT.SiO2, 3 * siCount)), sinter.mat(siliceous, sinterAmount));

				if (stacks[0].mMaterial == MT.Fe2O3) {
					// 8 limonite -> 5 Fe2O3 (water is driven off)
					for (OreDictMaterial limonite : new OreDictMaterial[] {MT.OREMATS.YellowLimonite, MT.OREMATS.BrownLimonite}) {
						RMx.Sintering.addRecipeX(true, 16, 32 * mult, ST.array(ST.tag(3), dust.mat(limonite, oreAmount / 5 * 8), ST.mul(totalOxygen, coalDust), dust.mat(MT.SiO2, 3 * siCount)), sinter.mat(siliceous, sinterAmount));
					}
				} else if (stacks[0].mMaterial == MT.OREMATS.Magnetite) {
					// 10 mineral sand = 7 magnetite + 3 siliceous gangue, which takes the place of the SiO2
					for (OreDictMaterial[] mineralSand : mineralSands()) {
						RMx.Sintering.addRecipeX(true, 16, 32 * mult, ST.array(ST.tag(2), dust.mat(mineralSand[0], oreAmount / 7 * 10), ST.mul(totalOxygen, coalDust)), sinter.mat(siliceous, sinterAmount));
					}
				}
			}

			// silica-fluxed ores, and the siliceous sinters
			addBlastFurnaceRecipes(stacks[0].mMaterial, oreAmount, true, false, new OreDictMaterial[] {MT.SiO2}, 3 * siCount, null, totalOxygen, mult, fe3si);
			addBlastFurnaceRecipes(siliceous, sinterAmount, false, true, null, 0, null, totalOxygen, mult, fe3si);
		}

		// Pidgeon Process
		RMx.BlastFurnace.addRecipeX(true, 8, 640, ST.array(dust.mat(MTx.CalcinedDolomite, 8), dust.mat(MT.Si, 1), dust.mat(MT.SiO2, 3)), ZL_FS, FL.array(MT.Mg.gas(2*U, false)), gem.mat(MTx.Slag, 10));
		RMx.BlastFurnace.addRecipeX(true, 8, 384, ST.array(dust.mat(MTx.MgO, 4), dust.mat(MTx.CaO, 2), dust.mat(MT.Si, 1)), ZL_FS, FL.array(MT.Mg.gas(2*U, false)), gem.mat(MTx.Slag, 5));

		// blast furnace gases
		RM.CryoDistillationTower.addRecipe0(true, 64,  128, FL.array(MTx.BlastFurnaceGas.gas(4*U10, true)), FL.array(MT.N.gas(177*U1000, false), MT.CO.gas(4*20*U1000, true), MT.CO2.gas(4*30*U1000, true), MT.H.gas(4*5*U1000, true), MT.He.gas(U1000, true), MT.Ne.gas(U1000, true), MT.Ar.gas(U1000, true)));
		FM.Burn.addRecipe0(true, -16, 1, MTx.BlastFurnaceGas.gas(3*U1000, true), FL.CarbonDioxide.make(1), ZL_IS);
		// fractional distillation of Zn-Cd vapour from the blast furnace separates out Cd
		RM.Distillery.addRecipe1(true, 16, 64, ST.tag(0), FL.array(MTx.ZnCdVapour.gas(U, true)), FL.array(MT.Cd.liquid(U9, false)), OM.dust(MT.Zn, 8*U9));
	}

	/**
	 * Adds blast furnace recipes for a material, as ore chunks + flux and/or as (pre-fluxed) sinters,
	 * each with every type of coal, with cold air and with hot blast, following the coal rules in addRecipes().
	 * If sinters are allowed and the material has a dust, the sintering recipes (dust + coal dust + flux -> sinter) are added as well.
	 * Recipes with inputs that don't fit in a single stack are skipped.
	 * @param amount the amount of the material per recipe, in material units
	 * @param fluxes the flux materials to make the ore and sinter recipes with, each in its own recipe
	 * @param fluxCount the amount of flux dust added to the ore and sinter recipes (0 for none)
	 * @param slag the slag material, of which fluxCount units are produced (null for none). It is liquid if the hottest product is above the slag's melting point, or solid (gems) otherwise.
	 * @param oxygen number of O atoms removed from the charge, costing coal (also the coal dust used for sintering)
	 * @param extra the number of additional coal per recipe (for sinters), or half of it (for ores). Also scales the duration.
	 * @param products the liquid or gaseous products, excluding the slag and BF gas
	 */
	private static void addBlastFurnaceRecipes(OreDictMaterial mat, long amount, boolean allowOres, boolean allowSinters, OreDictMaterial[] fluxes, long fluxCount, OreDictMaterial slag, long oxygen, long extra, FluidStack... products) {
		FluidStack[] fluidOutputs = products;
		ItemStack[] outputs = ZL_IS;
		if (slag != null && fluxCount > 0) {
			long temperature = 0;
			for (FluidStack product : products) temperature = Math.max(temperature, FL.temperature(product));
			if (temperature >= slag.mMeltingPoint) {
				fluidOutputs = Code.concatArrays(products, FL.array(slag.liquid(fluxCount * U, false)));
			} else {
				outputs = ST.array(gem.mat(slag, fluxCount));
			}
		}

		ItemStack[][] fluxStacks;
		if (fluxCount <= 0) {
			fluxStacks = new ItemStack[][] {ZL_IS};
		} else {
			fluxStacks = new ItemStack[fluxes.length][];
			for (int i = 0; i < fluxes.length; i++) fluxStacks[i] = ST.array(dust.mat(fluxes[i], fluxCount));
		}

		if (allowOres) for (OreDictPrefix ore : new OreDictPrefix[] {crushed, crushedTiny, crushedPurified, crushedPurifiedTiny, crushedCentrifuged, crushedCentrifugedTiny}) {
			ItemStack ores = ore.mat(mat, UT.Code.divup(amount * U, ore.mAmount));
			for (ItemStack[] flux : fluxStacks) addBlastFurnaceCharge(Code.concatArrays(ST.array(ores), flux), false, oxygen, extra, fluidOutputs, outputs);
		}

		if (allowSinters) {
			ItemStack sinterStack = sinter.mat(mat, amount), dustStack = dust.mat(mat, amount);
			// Materials without a dust (e.g. the siliceous sinters) have their sintering recipes added elsewhere
			if (dustStack != null && amount <= 64) {
				for (ItemStack coalDust : ST.array(dust.mat(MT.PetCoke, 1), dust.mat(MT.CoalCoke, 1), dust.mat(MT.LigniteCoke, 3), dust.mat(MT.Charcoal, 2), dust.mat(MT.C, 1))) {
					if (oxygen * coalDust.stackSize > 64) continue;
					for (ItemStack[] flux : fluxStacks) {
						RMx.Sintering.addRecipeX(true, 16, 32 * extra, Code.concatArrays(ST.array(ST.tag(3), dustStack, ST.mul(oxygen, coalDust)), flux), sinterStack);
					}
				}
			}
			addBlastFurnaceCharge(ST.array(sinterStack), true, oxygen, extra, fluidOutputs, outputs);
		}
	}

	/**
	 * Adds blast furnace recipes for a fixed charge with every type of coal, with cold air and with hot blast, following the coal rules in addRecipes().
	 * Recipes with inputs that don't fit in a single stack are skipped.
	 * @param charge the ore/dust (+ flux) or sinter inputs, without the coal
	 * @param sintered whether the charge consists of (pre-fluxed) sinters
	 * @param oxygen number of O atoms removed from the charge, costing coal
	 * @param extra the number of additional coal per recipe (for sinters), or half of it (for ores). Also scales the duration.
	 */
	private static void addBlastFurnaceCharge(ItemStack[] charge, boolean sintered, long oxygen, long extra, FluidStack[] fluidOutputs, ItemStack... outputs) {
		for (ItemStack stack : charge) if (stack == null || stack.stackSize > 64) return;
		for (ItemStack coal : ST.array(ingot.mat(MT.PetCoke, 1), ingot.mat(MT.CoalCoke, 1), ingot.mat(MT.LigniteCoke, 3), ingot.mat(MT.Charcoal, 2), gem.mat(MT.PetCoke, 1), gem.mat(MT.CoalCoke, 1), gem.mat(MT.LigniteCoke, 3), gem.mat(MT.Charcoal, 2))) {
			for (boolean hotBlast : new boolean[] {false, true}) {
				long CAmount, coalCount, duration;
				if (sintered) {
					CAmount   = hotBlast ? oxygen + extra : oxygen * 2 + extra;
					coalCount = hotBlast ? extra : oxygen + extra;
					duration  = (hotBlast ? 128 : 256) * extra;
				} else {
					CAmount   = hotBlast ? oxygen + 2 * extra : (oxygen + extra) * 2;
					coalCount = CAmount;
					duration  = (hotBlast ? 256 : 512) * extra;
				}
				if (coalCount * coal.stackSize > 64) continue;
				FluidStack air = hotBlast ? MTx.HotBlast.gas(U1000, true) : FL.Air.make(1);
				RMx.BlastFurnace.addRecipeX(true, 8, duration,
						Code.concatArrays(charge, ST.array(ST.mul(coalCount, coal))),
						FL.array(FL.mul(air, CAmount * 2500)),
						Code.concatArrays(fluidOutputs, FL.array(MTx.BlastFurnaceGas.gas(CAmount * 5 * U, false))),
						outputs
				);
			}
		}
	}

	private void addChemicalRefinementRecipes() {
		// Separation of mineral sands. The sifter is only half as efficient
		for (OreDictMaterial[] mineralSand : mineralSands()) {
			RM.MagneticSeparator.addRecipe1(true, 16, 32, new long[]{10000, 10000, 1000, 2500, 1000}, dust.mat(mineralSand[0], 10), dust.mat(MT.OREMATS.Magnetite, 7), dust.mat(mineralSand[1], 3), nugget.mat(MT.Au, 1), dustTiny.mat(MT.OREMATS.Ferrovanadium, 1), dustTiny.mat(MT.TiO2, 1));
			RM.Sifting          .addRecipe1(true, 16, 64, new long[]{10000, 10000, 1000, 2500, 1000}, dust.mat(mineralSand[0], 20), dust.mat(MT.OREMATS.Magnetite, 7), dust.mat(mineralSand[1], 13), nugget.mat(MT.Au, 1), dustTiny.mat(MT.OREMATS.Ferrovanadium, 1), dustTiny.mat(MT.TiO2, 1));
		}

		// Precipitation of Zn, P containing off-gases
		// Cd is lost when condensing directly
		RM.Freezer.addRecipe1(true, 16, 16, ST.tag(0), FL.array(MTx.ZnCdVapour.gas(U, true)), ZL_FS, nugget.mat(MT.Zn, 8));
		RM.Freezer.addRecipe1(true, 16, 16, ST.tag(0), FL.array(MTx.P_CO_Gas.gas(6*U, true)), FL.array(MT.CO.gas(5*U, false)), gem.mat(MT.P, 1));
		RM.Bath   .addRecipe1(true, 0, 128, ST.tag(0), FL.array(MTx.ZnCdVapour.gas(U, true)), FL.array(MT.Zn.liquid(8*U9, false)));
		RM.Bath   .addRecipe1(true, 0, 256, ST.tag(0), FL.array(MTx.P_CO_Gas.gas(6*U, true)), FL.array(MT.CO.gas(5*U, false)), gem.mat(MT.P, 1));

		// Acidic leaching for electrowinning
		RM.Bath.addRecipe1(true, 0, 256, new long[] { 1000 }, dust.mat(MTx.ZnO, 1), MT.H2SO4.liquid(7*U, true), MTx.ZnLeachingSolution.liquid(9*U, false), crushedCentrifugedTiny.mat(MTx.ZRR, 9));
		RM.Bath.addRecipe1(true, 0, 256, new long[] { 1000 }, dust.mat(MT.OREMATS.Smithsonite, 5), FL.array(MT.H2SO4.liquid(7*U, true)), FL.array(MTx.ZnLeachingSolution.liquid(9*U, false), MT.CO2.gas(3*U, false)), crushedCentrifugedTiny.mat(MTx.ZRR, 9));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MTx.CdO, 2), FL.array(MT.H2SO4.liquid(7*U, true)), FL.array(MT.H2O.liquid(3*U, false)), dust.mat(MTx.CdSO4, 6));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MT.Cd, 1), FL.array(MT.H2SO4.liquid(7*U, true)), FL.array(MT.H.gas(2*U, false)), dust.mat(MTx.CdSO4, 6));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MTx.CdSO4, 6), FL.array(MT.H2S.gas(3*U, true)), FL.array(MT.H2SO4.liquid(7*U, false)), dust.mat(MTx.CdS, 2));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MT.OREMATS.Garnierite, 1), FL.array(MT.H2SO4.liquid(7*U, true)), FL.array(MT.CyanVitriol.liquid(6*U, false), MT.H2O.liquid(3*U, false)));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MTx.CoO, 2), FL.array(MT.H2SO4.liquid(7*U, true)), FL.array(MT.RedVitriol.liquid(6*U, false), MT.H2O.liquid(3*U, false)));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MTx.MnO, 1), FL.array(MT.H2SO4.liquid(7*U, true)), FL.array(MT.GrayVitriol.liquid(6*U, false), MT.H2O.liquid(3*U, false)));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MT.MnO2, 1), MT.SO2.gas(3*U, true), MT.GrayVitriol.liquid(6*U, false), NI);
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MT.OREMATS.Cassiterite, 1), FL.array(MT.HCl.gas(8*U, true)), FL.array(MT.StannicChloride.liquid(5*U, false), MT.H2O.liquid(6*U, false)));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MTx.Fayalite, 7), MT.HCl.gas(8*U, true), MTx.FeCl2Solution.liquid(12*U, false), dust.mat(MT.SiO2, 3));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MT.Olivine, 7), FL.array(MT.HCl.gas(8*U, true)), FL.array(MTx.FeCl2Solution.liquid(6*U, false), MTx.MgCl2Solution.liquid(6*U, false)), dust.mat(MT.SiO2, 3));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MT.OREMATS.Malachite, 5), FL.array(MT.H2SO4.liquid(7*U, true)), FL.array(MT.BlueVitriol.liquid(6*U, false), MT.H2O.liquid(6*U2, false), MT.CO2.gas(3*U2, false)));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MT        .Azurite  , 5), FL.array(MT.H2SO4.liquid(7*U, true)), FL.array(MT.BlueVitriol.liquid(6*U, false), MT.H2O.liquid(12*U3, false), MT.CO2.gas(6*U3, false)));

		// Gold Cyanidation
		RM.Mixer.addRecipe1(true, 16, 64, dust.mat(MT.Au, 2), FL.array(MTx.NaCNSolution.liquid(24*U, true), MT.O.gas(U, true)), FL.array(MTx.NaAuC2N2.liquid(12*U, false), MTx.NaOHSolution.liquid(12*U, false)));
		RM.Mixer.addRecipe1(true, 16, 64, dust.mat(MT.Au, 2), FL.array(MTx.KCNSolution.liquid(24*U, true), MT.O.gas(U, true)), FL.array(MTx.KAuC2N2.liquid(12*U, false), MTx.KOHSolution.liquid(12*U, false)));

		RM.Bath.addRecipe1(true,  0,  256, new long[] {10000, 5000, 5000, 5000, 5000, 5000}, crushedPurified    .mat(MT.Au, 1), FL.array(MTx.NaCNSolution.liquid(6*U, true)), FL.array(MTx.NaAuC2N2.liquid(3*U, false), MTx.NaOHSolution.liquid(3*U, false), MT.H2O.liquid(3*U4, false)), crushedCentrifuged.mat(MT.Au, 1), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2));
		RM.Bath.addRecipe1(true,  0,  256, new long[] {10000, 5000, 5000, 5000, 5000, 5000}, crushedPurifiedTiny.mat(MT.Au, 9), FL.array(MTx.NaCNSolution.liquid(6*U, true)), FL.array(MTx.NaAuC2N2.liquid(3*U, false), MTx.NaOHSolution.liquid(3*U, false), MT.H2O.liquid(3*U4, false)), crushedCentrifuged.mat(MT.Au, 1), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2));
		RM.Bath.addRecipe1(true,  0,  256, new long[] {10000, 5000, 5000, 5000, 5000, 5000}, crushedPurified    .mat(MT.Au, 1), FL.array(MTx.KCNSolution .liquid(6*U, true)), FL.array(MTx.KAuC2N2 .liquid(3*U, false), MTx.KOHSolution .liquid(3*U, false), MT.H2O.liquid(3*U4, false)), crushedCentrifuged.mat(MT.Au, 1), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2));
		RM.Bath.addRecipe1(true,  0,  256, new long[] {10000, 5000, 5000, 5000, 5000, 5000}, crushedPurifiedTiny.mat(MT.Au, 9), FL.array(MTx.KCNSolution .liquid(6*U, true)), FL.array(MTx.KAuC2N2 .liquid(3*U, false), MTx.KOHSolution .liquid(3*U, false), MT.H2O.liquid(3*U4, false)), crushedCentrifuged.mat(MT.Au, 1), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2), crushedCentrifugedTiny.mat(MT.Au, 2));

		for (FluidStack water : FL.waters(6000)) {
			RM.Electrolyzer.addRecipe1(true, 32, 64, ST.tag(0), FL.array(MTx.NaAuC2N2.liquid(6 * U, true), water), FL.array(MTx.HCN.gas(6 * U, false), MT.H.gas(U, false), MT.O.gas(U, false)), dust.mat(MT.Au, 1), dust.mat(MT.NaOH, 3));
			RM.Electrolyzer.addRecipe1(true, 32, 64, ST.tag(0), FL.array(MTx.KAuC2N2.liquid(6 * U, true), water), FL.array(MTx.HCN.gas(6 * U, false), MT.H.gas(U, false), MT.O.gas(U, false)), dust.mat(MT.Au, 1), dust.mat(MT.KOH, 3));
		}

		// Ba, Sr chemistry
		for (OreDictMaterial coal : ANY.Coal.mToThis) if (coal != MT.Graphene) {
			RM.BurnMixer.addRecipe2(true, 16, 32, dust.mat(MT.OREMATS.Barite, 6), dust.mat(coal, 2), NF, MT.CO2.gas(6*U, false), dust.mat(MTx.BaS, 1));
			RM.BurnMixer.addRecipe2(true, 16, 32, dust.mat(MT.OREMATS.Celestine, 6), dust.mat(coal, 2), NF, MT.CO2.gas(6*U, false), dust.mat(MTx.SrS, 1));
		}
		RM.Bath.addRecipe1(true, 0, 64, dust.mat(MTx.BaS, 1), MT.NitricAcid.liquid(10*U, true), MT.H2S.gas(3*U, false), dust.mat(MTx.BaNO3, 1));
		RM.Bath.addRecipe1(true, 0, 64, dust.mat(MTx.BaS, 1), MT.HCl.gas(4*U, true), MT.H2S.gas(3*U, false), dust.mat(MTx.BaCl2, 1));
		for (FluidStack water : FL.waters(3000)) {
			RM.Mixer.addRecipe1(true, 16, 64, dust.mat(MTx.BaS, 1), FL.array(water, MT.CO2.gas(3 * U, true)), FL.array(MT.H2S.gas(3 * U, false)), dust.mat(MTx.BaCO3, 1));
			RM.Mixer.addRecipe1(true, 16, 64, dust.mat(MTx.SrS, 1), FL.array(water, MT.CO2.gas(3 * U, true)), FL.array(MT.H2S.gas(3 * U, false)), dust.mat(MTx.SrCO3, 1));
		}
		RM.Bath.addRecipe1(true, 0, 64, dust.mat(MTx.BaCO3, 1), FL.array(MT.HCl.gas(4*U, true)), FL.array(MT.H2O.liquid(3*U, false), MT.CO2.gas(3*U, false)), dust.mat(MTx.BaCl2, 1));
		RM.Bath.addRecipe1(true, 0, 64, dust.mat(MTx.BaO, 3), MT.Al.liquid(2*U, true), MT.Ba.liquid(3*U, false), dust.mat(MT.Al2O3, 5));
		RM.Bath.addRecipe1(true, 0, 64, dust.mat(MTx.SrO, 3), MT.Al.liquid(2*U, true), MT.Sr.liquid(3*U, false), dust.mat(MT.Al2O3, 5));

		// Carbonates, Acetates
		for (FluidStack water : FL.waters(3000)) {
			RM.Mixer.addRecipe1(true, 16, 64, dust.mat(MT.Na2CO3, 6), FL.array(MT.GrayVitriol.liquid(6*U, true), water), FL.array(MTx.Na2SO4Solution.liquid(10 * U, false)), dust.mat(MTx.MnCO3, 2));
			RM.Mixer.addRecipe1(true, 16, 32, dust.mat(MTx.MnCO3, 2), FL.array(MTx.AceticAcid.liquid(2*U, true), FL.mul(water, 3)), FL.array(MT.CO2.gas(3*U, false)), dust.mat(MTx.MnOAc2, 5));
			RM.Mixer.addRecipe1(true, 16, 32, dust.mat(MTx.CoO, 2), FL.array(MTx.AceticAcid.liquid(2*U, true), FL.mul(water, 3)), ZL_FS, dust.mat(MTx.CoOAc2, 5));
		}
		RM.Mixer.addRecipe0(true, 16, 64, FL.array(MT.GrayVitriol.liquid(6 * U, true), MTx.Na2CO3Solution.liquid(9*U, true)), FL.array(MTx.Na2SO4Solution.liquid(10 * U, false)), dust.mat(MTx.MnCO3, 2));

		// Metal oxides from thermal decomposition
		RMx.Thermolysis.addRecipe1(true, 16, 256, dust.mat(MTx.BaCO3, 1), NF, MT.CO2.gas(3*U, false), dust.mat(MTx.BaO, 1));
		RMx.Thermolysis.addRecipe1(true, 16, 256, dust.mat(MTx.BaNO3, 1), ZL_FS, FL.array(MT.NO2.gas(6*U, false), MT.O.gas(U, false)), dust.mat(MTx.BaO, 1));
		RMx.Thermolysis.addRecipe1(true, 16, 256, dust.mat(MTx.SrCO3, 1), NF, MT.CO2.gas(3*U, false), dust.mat(MTx.SrO, 1));
		RMx.Thermolysis.addRecipe1(true, 16, 256, dust.mat(MTx.MnCO3, 2), NF, MT.CO2.gas(3*U, false), dust.mat(MTx.MnO, 1));
		RMx.Thermolysis.addRecipe1(true, 16, 256, dust.mat(MTx.FeCO3, 2), NF, MT.CO2.gas(3*U, false), dust.mat(MTx.FeO, 2));
		RMx.Thermolysis.addRecipe1(true, 16, 256, dust.mat(MTx.Co3O4, 7), NF, MT.O.gas(U, false), dust.mat(MTx.CoO, 6));
		RMx.Thermolysis.addRecipe0(true, 16, 512, FL.array(MT.GreenVitriol.liquid(12*U, true)), FL.array(MT.SO2.gas(3*U, false), MT.SO3.gas(4*U, false)), dust.mat(MT.Fe2O3, 5));
		RMx.Thermolysis.addRecipe0(true, 16, 256, FL.array(MT.PinkVitriol.liquid(6*U, true)), FL.array(MT.SO2.gas(3*U, false), MT.O.gas(U, false)), dust.mat(MTx.MgO, 2));
		RMx.Thermolysis.addRecipe1(true, 16, 128, dust.mat(MTx.HgO, 1), ZL_FS, FL.array(MT.Hg.liquid(U2, false), MT.O.gas(U2, false)));

		// Bayer waste products processing
		RM.Centrifuge.addRecipe1(true, 16, 256, new long[] {10000, 3000, 2000, 1000, 1000, 500, 50}, dust.mat(MTx.RedMud, 1), dustTiny.mat(MT.Fe2O3, 9), dustTiny.mat(MT.Sodalite, 9), dustTiny.mat(MT.OREMATS.Wollastonite, 9), dustTiny.mat(MT.TiO2, 9), dustTiny.mat(MT.AlO3H3, 9), dustTiny.mat(MTx.Sc2O3, 9));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MTx.Sc2O3, 5), MT.HF.gas(12*U, true), MT.H2O.liquid(9*U, false), dust.mat(MTx.ScF3, 8));

		RM.Drying.addRecipe0(true, 16, 6000, MTx.BayerLiquor.liquid(6*U, true), FL.DistW.make(3000), dust.mat(MT.NaOH, 3));
		RM.Electrolyzer.addRecipe1(true, 64, 128, new long[] {10000, 2000}, ST.tag(1), FL.array(MTx.BayerLiquor.liquid(6*U, true), MT.Hg.liquid(9*U8, true)), FL.array(MTx.GaAmalgam.liquid(10*U8, false), MT.H.gas(U2, false), FL.Water.make(2250)), dust.mat(MT.NaOH, 3), dustSmall.mat(MT.V2O5, 7));

		for (FluidStack water : FL.waters(1500)) {
			RM.Mixer.addRecipe0(true, 16, 192, FL.array(MTx.GaAmalgam.liquid(10 * U, true), MTx.NaOHSolution.liquid(6 * U, true), water, FL.Oxygen.make(1500)), FL.array(MT.Hg.liquid(9 * U, false)), dust.mat(MTx.NaGaOH4, 10));
			RM.Mixer.addRecipe1(true, 16, 192, dust.mat(MT.NaOH, 3), FL.array(MTx.GaAmalgam.liquid(10 * U, true), FL.mul(water, 3), FL.Oxygen.make(1500)), FL.array(MT.Hg.liquid(9 * U, false)), dust.mat(MTx.NaGaOH4, 10));
		}
		RM.Electrolyzer.addRecipe2(true, 64, 512, ST.tag(1), dust.mat(MTx.NaGaOH4, 10), ZL_FS, FL.array(FL.Water.make(1500), FL.Oxygen.make(1500), MTx.NaOHSolution.liquid(6*U, false)), dust.mat(MT.Ga, 1));
		RM.Bath.addRecipe1(true, 0, 100, dust.mat(MTx.NaGaOH4, 20), MT.HCl.gas(4*U, true), FL.Saltwater.make(16000), dust.mat(MTx.Ga2O3, 5));
		RM.Roasting.addRecipe1(true, 16, 64, dust.mat(MT.Ga, 2), MT.O.gas(3*U, true), NF, dust.mat(MTx.Ga2O3, 5));

		// Zn byproducts
		RM.Bath.addRecipe1(true, 0, 256  , dustTiny.mat(MT.Zn, 1), FL.array(MTx.ZnLeachingSolution.liquid(9  *U, true)), FL.array(MT.WhiteVitriol.liquid(6  *U, false), MT.H2O.liquid(3  *U, false)), dustTiny.mat(MT.Cd, 1));
		RM.Bath.addRecipe1(true, 0, 256*9, dust    .mat(MT.Zn, 1), FL.array(MTx.ZnLeachingSolution.liquid(9*9*U, true)), FL.array(MT.WhiteVitriol.liquid(6*9*U, false), MT.H2O.liquid(3*9*U, false)), dust    .mat(MT.Cd, 1));
		RM.Bath.addRecipe1(true, 0, 512, dust.mat(MTx.ZnSlag, 1), MT.H2SO4.liquid(8*U, true), MTx.GeGaInSulfateSolution.liquid(7*U, false), dust.mat(MT.SiO2, 1), dust.mat(MT.CaSO4, 1));
		RM.Bath.addRecipe1(true, 0, 512, dust.mat(MTx.ZRR, 1), MT.H2SO4.liquid(8*U, true), MTx.GeGaInSulfateSolution.liquid(7*U, false), dust.mat(MTx.Tl2SO4, 1));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MTx.TannicAcid, 1), MTx.GeGaInSulfateSolution.liquid(7*U, true), MTx.GaInSulfateSolution.liquid(7*U, false), dust.mat(MTx.GeTannate, 1));

		for (FluidStack water : FL.waters(1000)) {
			RM.Electrolyzer.addRecipe1(true, 64, 64, dust.mat(MTx.Tl2SO4, 7), FL.array(FL.mul(water, 3)), FL.array(MT.H2SO4.liquid(7 * U, false), MT.O.gas(U, false)), dust.mat(MT.Tl, 2));
			RM.Bath.addRecipe1(true, 0, 512, dust.mat(MTx.GeTannate, 1), FL.mul(water, 2), MTx.Tannin.liquid(2 * U, false), dust.mat(MTx.GeO2, 1));
		}
		RM.Bath.addRecipe1(true, 0, 64, dust.mat(MT.NaOH, 2*3), MTx.GaInSulfateSolution.liquid(7*U, true), MTx.GaOHNa2SO4Solution.liquid(11*U, false), dust.mat(MTx.InO3H3, 2), dustTiny.mat(MTx.InO3H3, 3));
		RM.Drying.addRecipe1(true, 16, 18000, dust.mat(MTx.InO3H3, 14), NF, FL.DistW.make(9000), dust.mat(MTx.In2O3, 5));
		RM.Bath.addRecipe1(true, 0, 256, dust.mat(MT.NaOH, 1), MTx.GaOHNa2SO4Solution.liquid(11*U, true), MTx.Na2SO4Solution.liquid(10*U, false), dust.mat(MTx.NaGaOH4, 3), dustTiny.mat(MTx.NaGaOH4, 3));

		// Coal Ash byproducts
		RM.MagneticSeparator.addRecipe1(true, 16, 144, new long[]{ 10000, 500, 500, 500, 500, 500 }, dust.mat(MT.DarkAsh, 1), dustSmall.mat(MTx.CoalAshNonmagResidue, 3), dustSmall.mat(MT.OREMATS.Magnetite, 4), dustSmall.mat(MT.OREMATS.Ilmenite, 4), dustSmall.mat(MT.ClayRed, 4), dustSmall.mat(MT.ClayBrown, 4), dustSmall.mat(MT.Bentonite, 4));
		RM.Bath.addRecipe1(true, 0, 64, new long[]{ 2500, 2500, 2500 }, dust     .mat(MTx.CoalAshNonmagResidue, 3), MT.H2SO4.liquid(7*U , true), MTx.CoalAshLeachingSolution.liquid(8*U , false), dustSmall.mat(MT.OREMATS.Wollastonite, 12), dustSmall.mat(MT.SiO2, 6), dustSmall.mat(MT.C, 6));
		RM.Bath.addRecipe1(true, 0, 64, new long[]{ 625 , 625 , 625  }, dustSmall.mat(MTx.CoalAshNonmagResidue, 3), MT.H2SO4.liquid(7*U4, true), MTx.CoalAshLeachingSolution.liquid(8*U4, false), dustSmall.mat(MT.OREMATS.Wollastonite, 12), dustSmall.mat(MT.SiO2, 6), dustSmall.mat(MT.C, 6));
		// 1/4 Ge(SO4)2 + 2/4 H2C2O4 -> 1/4 Ge(C2O4)2 + 2/4 H2SO4
		RM.Bath.addRecipe1(true, 0, 1080, OM.dust(MTx.OxalicAcid, 4*8*U), FL.array(MTx.CoalAshLeachingSolution.liquid(216*U, true)), FL.array(MT.VitriolOfClay.liquid(7*17*U, false), MT.H2O.liquid(21*3*U, false), MTx.DiluteH2SO4.liquid(4*10*U, false)), OM.dust(MTx.GeOxalate, 2*13*U));
		RMx.Thermolysis.addRecipe1(true, 16, 64, dust.mat(MTx.GeOxalate, 13), ZL_FS, FL.array(MT.CO.gas(4*U, false), MT.CO2.gas(6*U, false)), dust.mat(MTx.GeO2, 3));
		RMx.Thermolysis.addRecipe1(true, 16, 16, dustSmall.mat(MTx.GeOxalate, 13), ZL_FS, FL.array(MT.CO.gas(U, false), MT.CO2.gas(6*U4, false)), dustSmall.mat(MTx.GeO2, 3));

		// GeO2 reduction in mixer
		RM.Mixer.addRecipe1(true, 16, 64, dust.mat(MTx.GeO2, 3), MT.H.gas(4*U, true), MT.H2O.liquid(6*U, false), dust.mat(MT.Ge, 1));

		// Pollucite, Lepidolite
		for (FluidStack water : FL.waters(3000))
			RM.Bath.addRecipeX(true, 0, 520, ST.array(dust.mat(MT.OREMATS.Pollucite, 26), dust.mat(MTx.CaO, 8), dust.mat(MT.CaCl2, 3)), water, MTx.CsRbClSolution.liquid(5 * U, false), dust.mat(MT.OREMATS.Wollastonite, 20), dust.mat(MT.Al2O3, 5));
		RM.Bath.addRecipe1(true, 0, 512, dust.mat(MT.OREMATS.Lepidolite, 21), MT.H2SO4.liquid(21*U, true), MTx.LepidoliteLeachingSolution.liquid(28*U, false), dust.mat(MT.SiO2, 12));
		RM.Bath.addRecipe1(true, 0, 128, dust.mat(MT.KOH, 9), MTx.LepidoliteLeachingSolution.liquid(28*U, true), MTx.LiKRbSulfateSolution.liquid(30*U, false), dust.mat(MT.AlO3H3, 7));

		RM.Bath.addRecipe1(true, 0, 500, OPx.cationXResin.mat(MT.H, 6), FL.array(MTx.CsRbClSolution.liquid(30*U, true)), FL.array(MTx.ConcHCl.liquid(30*U, false)), OPx.cationXResin.mat(MT.Cs, 5), OPx.cationXResin.mat(MT.Rb, 1));
		RM.Bath.addRecipe1(true, 0, 900, OPx.cationXResin.mat(MT.H, 12), MTx.LiKRbSulfateSolution.liquid(60*U, true), MTx.DiluteH2SO4.liquid(60*U, false), OPx.cationXResin.mat(MT.K, 8), OPx.cationXResin.mat(MT.Li, 2), OPx.cationXResin.mat(MT.Rb, 2));
	}

	private void addMiscSinteringRecipes() {
		// Sintering dusts into chunks
		RMx.Sintering.add(new RecipeMapHandlerPrefixSintering(dust,      1, NF, 16, 0, 0, NF, ingot , 1, ST.tag(1), NI, true, false, false, lowHeatSintering));
		RMx.Sintering.add(new RecipeMapHandlerPrefixSintering(dustSmall, 1, NF, 16, 0, 0, NF, chunk , 1, ST.tag(1), NI, true, false, false, lowHeatSintering));
		RMx.Sintering.add(new RecipeMapHandlerPrefixSintering(dustTiny,  1, NF, 16, 0, 0, NF, nugget, 1, ST.tag(1), NI, true, false, false, lowHeatSintering));
		RMx.Sintering.add(new RecipeMapHandlerPrefixSintering(dust,      1, NF, 96, 0, 0, NF, ingot , 1, ST.tag(1), NI, true, false, false, highHeatSintering));
		RMx.Sintering.add(new RecipeMapHandlerPrefixSintering(dustSmall, 1, NF, 96, 0, 0, NF, chunk , 1, ST.tag(1), NI, true, false, false, highHeatSintering));
		RMx.Sintering.add(new RecipeMapHandlerPrefixSintering(dustTiny,  1, NF, 96, 0, 0, NF, nugget, 1, ST.tag(1), NI, true, false, false, highHeatSintering));

		// misc sintering
		RMx.Sintering.addRecipeX(true, 16, 64  , ST.array(ST.tag(2), dust.mat(MTx.CoO, 2), dust.mat(MT.Al2O3, 5)), dust.mat(MTx.CobaltBlue, 7));
		RMx.Sintering.addRecipeX(true, 96, 2048, ST.array(ST.tag(2), dust.mat(MT.Ad, 3), dust.mat(MT.Vb, 1)), ingot.mat(MT.Vibramantium, 4));

		// Sintered carbides and limonite to hematite
		for (ItemStack coal : ST.array(dust.mat(MT.PetCoke, 1), dust.mat(MT.LigniteCoke, 3),  dust.mat(MT.CoalCoke, 1), dust.mat(MT.C, 1) )) {
			RMx.Sintering.addRecipeX(true, 96, 334, ST.array(ST.tag(2), dust.mat(MT.W, 1), ST.copy(coal)), ingot.mat(MT.TungstenCarbide, 2));
			RMx.Sintering.addRecipeX(true, 96, 1400, ST.array(ST.tag(3), dust.mat(MT.Ta, 4), dust.mat(MT.Hf, 1), ST.mul(5, coal)), ingot.mat(MT.Ta4HfC5, 10));
			RMx.Sintering.addRecipeX(true, 192, 1746, ST.array(ST.tag(3), dust.mat(MT.Ke, 6), dust.mat(MT.Nq, 2), ST.mul(1, coal)), ingot.mat(MT.Trinaquadalloy, 9));
		}
	}

	private void addMetallothermicReductionRecipes() {
		// Aluminothermic reduction
		RMx.Thermite.addRecipe(0, 10, OMx.stacks(MT.Al, 10*U, MT .V2O5 , 21*U), 600, OM.stack(MT.V , 6*U), OM.stack(MT.Al2O3, 25*U));
		RMx.Thermite.addRecipe(0, 10, OMx.stacks(MT.Al, 10*U, MT .Nb2O5, 21*U), 600, OM.stack(MT.Nb, 6*U), OM.stack(MT.Al2O3, 25*U));
		RMx.Thermite.addRecipe(0, 10, OMx.stacks(MT.Al, 10*U, MT .Ta2O5, 21*U), 600, OM.stack(MT.Ta, 6*U), OM.stack(MT.Al2O3, 25*U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.Cr2O3, 5 *U), 600, OM.stack(MT.Cr, 2*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.MoO3 , 4 *U), 600, OM.stack(MT.Mo,   U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MT .WO3  , 4 *U), 600, OM.stack(MT.W ,   U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 4 , OMx.stacks(MT.Al, 4 *U, MT .MnO2 , 3 *U), 600, OM.stack(MT.Mn, 3*U), OM.stack(MT.Al2O3, 10*U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.MnO  , 3 *U), 600, OM.stack(MT.Mn, 3*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MT .Fe2O3, 5 *U), 600, OM.stack(MT.Fe, 2*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 8 , OMx.stacks(MT.Al, 8 *U, MT.OREMATS.Magnetite, 21*U), 600, OM.stack(MT.Fe, 9*U), OM.stack(MT.Al2O3, 20*U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.FeO  , 6 *U), 600, OM.stack(MT.Fe, 3*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 8 , OMx.stacks(MT.Al, 8 *U, MTx.Co3O4, 21*U), 600, OM.stack(MT.Co, 9*U), OM.stack(MT.Al2O3, 20*U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.CoO  , 6 *U), 600, OM.stack(MT.Co, 3*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.BaO  , 3 *U), 600, OM.stack(MT.Ba, 3*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.SrO  , 3 *U), 600, OM.stack(MT.Sr, 3*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MT .Li2O , 9 *U), 600, OM.stack(MT.Li, 6*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 4 , OMx.stacks(MT.Al, 4 *U, MT .SiO2 , 9 *U), 600, OM.stack(MT.Si, 3*U), OM.stack(MT.Al2O3, 10*U));
		RMx.Thermite.addRecipe(0, 4 , OMx.stacks(MT.Al, 4 *U, MTx.GeO2 , 9 *U), 600, OM.stack(MT.Ge, 3*U), OM.stack(MT.Al2O3, 10*U));
		RMx.Thermite.addRecipe(0, 4 , OMx.stacks(MT.Al, 4 *U, MT.OREMATS.Cassiterite, 3*U), 600, OM.stack(MT.Sn, 3*U), OM.stack(MT.Al2O3, 10*U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MT.OREMATS.Garnierite , 3*U), 600, OM.stack(MT.Ni, 3*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.CuO  , 3 *U), 600, OM.stack(MT.Cu, 3*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.PbO  , 3 *U), 600, OM.stack(MT.Pb, 3*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.Sb2O3, 5 *U), 600, OM.stack(MT.Sb, 2*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.Bi2O3, 5 *U), 600, OM.stack(MT.Bi, 2*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.In2O3, 5 *U), 600, OM.stack(MT.In, 2*U), OM.stack(MT.Al2O3, 5 *U));
		RMx.Thermite.addRecipe(0, 2 , OMx.stacks(MT.Al, 2 *U, MTx.Ga2O3, 5 *U), 600, OM.stack(MT.Ga, 2*U), OM.stack(MT.Al2O3, 5 *U));

		// Calcinothermic reduction
		RMx.Thermite.addRecipe(0, 5, OMx.stacks(MT.Ca, 5*U, MT .V2O5 , 7*U), 600, OM.stack(MT.V , 2*U), OM.stack(MTx.CaO, 10*U));
		RMx.Thermite.addRecipe(0, 5, OMx.stacks(MT.Ca, 5*U, MT .Nb2O5, 7*U), 600, OM.stack(MT.Nb, 2*U), OM.stack(MTx.CaO, 10*U));
		RMx.Thermite.addRecipe(0, 5, OMx.stacks(MT.Ca, 5*U, MT .Ta2O5, 7*U), 600, OM.stack(MT.Ta, 2*U), OM.stack(MTx.CaO, 10*U));
		RMx.Thermite.addRecipe(0, 3, OMx.stacks(MT.Ca, 3*U, MTx.Cr2O3, 5*U), 600, OM.stack(MT.Cr, 2*U), OM.stack(MTx.CaO, 6 *U));
		RMx.Thermite.addRecipe(0, 3, OMx.stacks(MT.Ca, 3*U, MTx.MoO3 , 4*U), 600, OM.stack(MT.Mo,   U), OM.stack(MTx.CaO, 6 *U));
		RMx.Thermite.addRecipe(0, 3, OMx.stacks(MT.Ca, 3*U, MT .WO3  , 4*U), 600, OM.stack(MT.W ,   U), OM.stack(MTx.CaO, 6 *U));
		RMx.Thermite.addRecipe(0, 2, OMx.stacks(MT.Ca, 2*U, MT .MnO2 , U  ), 600, OM.stack(MT.Mn,   U), OM.stack(MTx.CaO, 4 *U));
		RMx.Thermite.addRecipe(0, 1, OMx.stacks(MT.Ca, U  , MTx.MnO  , U  ), 600, OM.stack(MT.Mn,   U), OM.stack(MTx.CaO, 2 *U));
		RMx.Thermite.addRecipe(0, 3, OMx.stacks(MT.Ca, 3*U, MT .Fe2O3, 5*U), 600, OM.stack(MT.Fe, 2*U), OM.stack(MTx.CaO, 6 *U));
		RMx.Thermite.addRecipe(0, 4, OMx.stacks(MT.Ca, 4*U, MT.OREMATS.Magnetite, 7*U), 600, OM.stack(MT.Fe, 3*U), OM.stack(MTx.CaO, 8*U));
		RMx.Thermite.addRecipe(0, 2, OMx.stacks(MT.Ca, U  , MTx.FeO  , 2*U), 600, OM.stack(MT.Fe,   U), OM.stack(MTx.CaO, 2 *U));
		RMx.Thermite.addRecipe(0, 4, OMx.stacks(MT.Ca, 4*U, MTx.Co3O4, 7*U), 600, OM.stack(MT.Co, 3*U), OM.stack(MTx.CaO, 8 *U));
		RMx.Thermite.addRecipe(0, 1, OMx.stacks(MT.Ca, U  , MTx.CoO  , 2*U), 600, OM.stack(MT.Co,   U), OM.stack(MTx.CaO, 2 *U));
		RMx.Thermite.addRecipe(0, 1, OMx.stacks(MT.Ca, U  , MTx.BaO  , U  ), 600, OM.stack(MT.Ba,   U), OM.stack(MTx.CaO, 2 *U));
		RMx.Thermite.addRecipe(0, 1, OMx.stacks(MT.Ca, U  , MTx.SrO  , U  ), 600, OM.stack(MT.Sr,   U), OM.stack(MTx.CaO, 2 *U));
		RMx.Thermite.addRecipe(0, 2, OMx.stacks(MT.Ca, 2*U, MT .SiO2 , 3*U), 600, OM.stack(MT.Si,   U), OM.stack(MTx.CaO, 4 *U));
		RMx.Thermite.addRecipe(0, 2, OMx.stacks(MT.Ca, 2*U, MTx.GeO2 , 3*U), 600, OM.stack(MT.Ge,   U), OM.stack(MTx.CaO, 4 *U));
		RMx.Thermite.addRecipe(0, 2, OMx.stacks(MT.Ca, 2*U, MT.OREMATS.Cassiterite, U), 600, OM.stack(MT.Sn   , U), OM.stack(MTx.CaO, 4*U));
		RMx.Thermite.addRecipe(0, 1, OMx.stacks(MT.Ca, U  , MT.OREMATS.Garnierite , U), 600, OM.stack(MT.Ni   , U), OM.stack(MTx.CaO, 2*U));
		RMx.Thermite.addRecipe(0, 1, OMx.stacks(MT.Ca, U  , MTx.CuO  , U  ), 600, OM.stack(MT.Cu,   U), OM.stack(MTx.CaO, 2 *U));
		RMx.Thermite.addRecipe(0, 1, OMx.stacks(MT.Ca, U  , MTx.PbO  , U  ), 600, OM.stack(MT.Pb,   U), OM.stack(MTx.CaO, 2 *U));
		RMx.Thermite.addRecipe(0, 3, OMx.stacks(MT.Ca, 3*U, MTx.Sb2O3, 5*U), 600, OM.stack(MT.Sb, 2*U), OM.stack(MTx.CaO, 6 *U));
		RMx.Thermite.addRecipe(0, 3, OMx.stacks(MT.Ca, 3*U, MTx.Bi2O3, 5*U), 600, OM.stack(MT.Bi, 2*U), OM.stack(MTx.CaO, 6 *U));
		RMx.Thermite.addRecipe(0, 3, OMx.stacks(MT.Ca, 3*U, MTx.In2O3, 5*U), 600, OM.stack(MT.In, 2*U), OM.stack(MTx.CaO, 6 *U));
		RMx.Thermite.addRecipe(0, 3, OMx.stacks(MT.Ca, 3*U, MTx.Ga2O3, 5*U), 600, OM.stack(MT.Ga, 2*U), OM.stack(MTx.CaO, 6 *U));
		RMx.Thermite.addRecipe(0, 3, OMx.stacks(MT.Ca, 3*U, MTx.ScF3 , 8*U), 600, OM.stack(MT.Sc, 2*U), OM.stack(MT.CaF2, 9 *U));
		RMx.Thermite.addRecipe(0, 4, OMx.stacks(MT.Ca, 4*U, MT.Adamantine, 7*U), 600, OM.stack(MT.Ad, 3*U), OM.stack(MTx.CaO, 8*U));

		// Silicothermic reduction

		// reduction to FeV: 2 V2O5 + 5 Fe3Si + 5 CaO -> 4 FeV + 11 Fe (steel) + 5 CaSiO3
		// Leftover steel in the vessel alloys with the next Fe3Si into Electrical Steel, so that has to work too: 2 V2O5 + 5 Fe15Si + 5 CaO -> 4 FeV + 71 Fe (steel) + 5 CaSiO3
		RMx.Thermite.addRecipe(0, OMx.stacks(MT.V2O5, 14*U, MTx.Fe3Si         , 20*U, MTx.CaO, 10*U), 1650+C, OM.stack(MT.VanadiumSteel, 8*U), OM.stack(MT.Steel, 11*U), OM.stack(MTx.Slag, 25*U));
		RMx.Thermite.addRecipe(0, OMx.stacks(MT.V2O5, 14*U, MT.ElectricalSteel, 80*U, MTx.CaO, 10*U), 1650+C, OM.stack(MT.VanadiumSteel, 8*U), OM.stack(MT.Steel, 71*U), OM.stack(MTx.Slag, 25*U));

		// Direct alloying with vanadium slag, bypasses V2O5: 2 FeV2O4 + 4 Fe3Si + 4 CaO -> 4 FeV + 10 Fe (steel) + 4 CaSiO3
		// In a hot converter, the steel and Fe3Si may alloy into Electrical Steel first: 2 FeV2O4 + 4 Fe15Si + 4 CaO -> 4 FeV + 58 Fe (steel) + 4 CaSiO3
		RMx.Thermite.addRecipe(0, OMx.stacks(MTx.Coulsonite, 14*U, MTx.Fe3Si         , 16*U, MTx.CaO, 8*U), MT.VanadiumSteel.mMeltingPoint, OM.stack(MT.VanadiumSteel, 8*U), OM.stack(MT.Steel, 10*U), OM.stack(MTx.Slag, 20*U));
		RMx.Thermite.addRecipe(0, OMx.stacks(MTx.Coulsonite, 14*U, MT.ElectricalSteel, 64*U, MTx.CaO, 8*U), MT.VanadiumSteel.mMeltingPoint, OM.stack(MT.VanadiumSteel, 8*U), OM.stack(MT.Steel, 58*U), OM.stack(MTx.Slag, 20*U));

		// Reduction of As, Sb with Fe
		RM.Mixer.addRecipe2(true, 16, 64, dust.mat(MTx.As2O3, 5), dust.mat(MT.Fe, 2), ZL_FS, FL.array(MT.As.gas(2*U, false)), dust.mat(MT.Fe2O3, 5));
		RM.Mixer.addRecipe2(true, 16, 64, dust.mat(MT.OREMATS.Realgar, 2), dust.mat(MT.Fe, 1), ZL_FS, FL.array(MT.As.gas(U, false)), dust.mat(MTx.FeS, 2));
		RM.Mixer.addRecipe2(true, 16, 64, dust.mat(MT.OREMATS.Stibnite, 5), dust.mat(MT.Fe, 3), ZL_FS, FL.array(MT.Sb.liquid(2*U, false)), dust.mat(MTx.FeS, 6));
	}

	private void addConverterRecipes() {
		// (Acidic/simple) Bessemer Process
		RMx.Bessemer.addRecipe(0, 3, OMx.stacks(OM.stack(MT .PigIron          , 12*U), OM.stack(MT.Air, 6*U)), MT .PigIron          .mMeltingPoint, OM.stack(MT.Steel        , 10*U));
		RMx.Bessemer.addRecipe(0, 3, OMx.stacks(OM.stack(MT .IronCast         , 12*U), OM.stack(MT.Air, 6*U)), MT .IronCast         .mMeltingPoint, OM.stack(MT.Steel        , 10*U));
		RMx.Bessemer.addRecipe(0, 6, OMx.stacks(OM.stack(MTx.Cementite        , 12*U), OM.stack(MT.Air, 9*U)), MTx.Cementite        .mMeltingPoint, OM.stack(MT.Steel        , 10*U));
		RMx.Bessemer.addRecipe(0, 6, OMx.stacks(OM.stack(MTx.MeteoricCementite, 12*U), OM.stack(MT.Air, 9*U)), MTx.MeteoricCementite.mMeltingPoint, OM.stack(MT.MeteoricSteel, 10*U));

		OreDictMaterialStack[][] fluxes = new OreDictMaterialStack[][] {
				OMx.stacks(MTx.MgO, U, MTx.CaO, U),
				OMx.stacks(MTx.CalcinedDolomite, 2*U),
		};
		for (OreDictMaterialStack[] flux : fluxes) {
			// Basic Bessemer Process
			RMx.Bessemer.addRecipe(0, 3, Code.concatArrays(OMx.stacks(OM.stack(MT .PigIron          , 18*U), OM.stack(MT.Air, 9*U)), OMx.mul(2, flux)), MT .PigIron          .mMeltingPoint, OM.stack(MT.Steel        , 16*U), OM.stack(MTx.ConverterSlag, 4*U));
			RMx.Bessemer.addRecipe(0, 3, Code.concatArrays(OMx.stacks(OM.stack(MT .IronCast         , 18*U), OM.stack(MT.Air, 6*U)), OMx.mul(2, flux)), MT .IronCast         .mMeltingPoint, OM.stack(MT.Steel        , 16*U), OM.stack(MTx.ConverterSlag, 4*U));
			RMx.Bessemer.addRecipe(0, 6, Code.concatArrays(OMx.stacks(OM.stack(MTx.Cementite        , 18*U), OM.stack(MT.Air, 12*U)), OMx.mul(2, flux)), MTx.Cementite        .mMeltingPoint, OM.stack(MT.Steel        , 16*U), OM.stack(MTx.ConverterSlag, 4*U));
			RMx.Bessemer.addRecipe(0, 6, Code.concatArrays(OMx.stacks(OM.stack(MTx.MeteoricCementite, 18*U), OM.stack(MT.Air, 12*U)), OMx.mul(2, flux)), MTx.MeteoricCementite.mMeltingPoint, OM.stack(MT.MeteoricSteel, 16*U), OM.stack(MTx.ConverterSlag, 4*U));

			// Basic Oxygen Process
			RMx.BOF.addRecipe(0, 4, Code.concatArrays(OMx.stacks(OM.stack(MT .PigIron          , 18*U), OM.stack(MT.O, 4*U)), OMx.mul(2, flux)), MT .PigIron          .mMeltingPoint, OM.stack(MT.Steel        , 17*U), OMx.stacks(MTx.ConverterSlag, 4*U, MT.CO, 7*2*U));
			RMx.BOF.addRecipe(0, 3, Code.concatArrays(OMx.stacks(OM.stack(MT .IronCast         , 18*U), OM.stack(MT.O, 3*U)), OMx.mul(2, flux)), MT .IronCast         .mMeltingPoint, OM.stack(MT.Steel        , 17*U), OMx.stacks(MTx.ConverterSlag, 4*U, MT.CO, 9*U));
			RMx.BOF.addRecipe(0, 6, Code.concatArrays(OMx.stacks(OM.stack(MTx.Cementite        , 18*U), OM.stack(MT.O, 6*U)), OMx.mul(2, flux)), MTx.Cementite        .mMeltingPoint, OM.stack(MT.Steel        , 17*U), OMx.stacks(MTx.ConverterSlag, 4*U, MT.CO, 10*2*U));
			RMx.BOF.addRecipe(0, 6, Code.concatArrays(OMx.stacks(OM.stack(MTx.MeteoricCementite, 18*U), OM.stack(MT.O, 6*U)), OMx.mul(2, flux)), MTx.MeteoricCementite.mMeltingPoint, OM.stack(MT.MeteoricSteel, 17*U), OMx.stacks(MTx.ConverterSlag, 4*U, MT.CO, 10*2*U));

			RMx.BOF.addRecipe(0, 4, Code.concatArrays(OMx.stacks(OM.stack(MT .PigIron          , 10*U), OM.stack(MTx.HBI, 15*U), OM.stack(MT.O, 4*U)), OMx.mul(2, flux)), MT .PigIron          .mMeltingPoint, OM.stack(MT.Steel        , 24*U), OMx.stacks(MTx.ConverterSlag, 4*U, MT.CO, 23*2*U5));
			RMx.BOF.addRecipe(0, 3, Code.concatArrays(OMx.stacks(OM.stack(MT .IronCast         , 10*U), OM.stack(MTx.HBI, 15*U), OM.stack(MT.O, 3*U)), OMx.mul(2, flux)), MT .IronCast         .mMeltingPoint, OM.stack(MT.Steel        , 24*U), OMx.stacks(MTx.ConverterSlag, 4*U, MT.CO, 2*2*U+8*2*U5));
			RMx.BOF.addRecipe(0, 5, Code.concatArrays(OMx.stacks(OM.stack(MTx.Cementite        , 10*U), OM.stack(MTx.HBI, 15*U), OM.stack(MT.O, 6*U)), OMx.mul(2, flux)), MTx.Cementite        .mMeltingPoint, OM.stack(MT.Steel        , 24*U), OMx.stacks(MTx.ConverterSlag, 4*U, MT.CO, 5*2*U+8*2*U5));
			RMx.BOF.addRecipe(0, 5, Code.concatArrays(OMx.stacks(OM.stack(MTx.MeteoricCementite, 10*U), OM.stack(MTx.HBI, 15*U), OM.stack(MT.O, 6*U)), OMx.mul(2, flux)), MTx.MeteoricCementite.mMeltingPoint, OM.stack(MT.MeteoricSteel, 24*U), OMx.stacks(MTx.ConverterSlag, 4*U, MT.CO, 5*2*U+8*2*U5));
		}

		// Vanadium slag route: 2 (Fe5C)6V2 + 19 O -> 58 Fe (steel) + 2 FeV2O4 + 11 CO (the remaining C stays in the steel)
		RMx.Bessemer.addRecipe(0, 15, OMx.stacks(MTx.VPigIron, 64*U, MT.Air, 42*U), MTx.VPigIron.mMeltingPoint, OM.stack(MT.Steel, 50*U), OM.stack(MTx.Coulsonite, 14*U)); // like for pig iron, 1/6 of the Fe is lost
		RMx.BOF     .addRecipe(0, 14, OMx.stacks(MTx.VPigIron, 64*U, MT.O  , 19*U), MTx.VPigIron.mMeltingPoint, OM.stack(MT.Steel, 58*U), OM.stack(MTx.Coulsonite, 14*U), OM.stack(MT.CO, 11*2*U));


		// Converter slag reprocessing
		RM.MagneticSeparator.addRecipe1(true, 512, 128, new long[]{500, 1000, 2500, 5000, 400, 400}, dust.mat(MTx.ConverterSlag, 1), dustSmall.mat(MTx.CaO, 4), dustSmall.mat(MTx.MgO, 4), dustSmall.mat(MT.OREMATS.Wollastonite, 4), dustSmall.mat(MTx.FeO, 4), dustSmall.mat(MT.Phosphorus, 4), dustSmall.mat(MTx.MnO, 4));
		RM.MagneticSeparator.addRecipe1(true, 512, 128, new long[]{100, 1000, 6250, 2500, 75 , 75 }, dust.mat(MTx.DRISlag      , 1), dustSmall.mat(MTx.CaO, 4), dustSmall.mat(MTx.MgO, 4), dustSmall.mat(MT.OREMATS.Wollastonite, 4), dustSmall.mat(MTx.FeO, 4), dustSmall.mat(MT.Phosphorus, 4), dustSmall.mat(MTx.MnO, 4));
	}

	private void addFerrotungstenRecipes() {
		// Must stay below 1970 K, where WO3 and the tungstates boil
		final long reductionTemp = 1650+C;

		// From the elements
		for (OreDictMaterial steel : new OreDictMaterial[] { MT.Steel, MT.MeteoricSteel }) {
			for (OreDictMaterial tungsten : new OreDictMaterial[] { MT.W, MT.TungstenSintered }) {
				RMx.EAF.addRecipe(0, OMx.stacks(steel, U, tungsten, U), MTx.FeW.mMeltingPoint, OM.stack(MTx.FeW, 2*U));
			}
		}

		// Carbothermic reduction: WO3 + 3 C -> W + 3 CO. The W stays solid in the EAF, unless there is steel to alloy with.
		RMx.EAF.addRecipe(0, OMx.stacks(MT.WO3, 4*U, MT.C, 3*U), reductionTemp, OM.stack(MT.W, U), OM.stack(MT.CO, 3*2*U));
		// Silicothermic reduction: 2 WO3 + 3 Fe3Si + 3 CaO -> 2 FeW + 7 Fe (steel) + 3 CaSiO3
		// or with the Electrical Steel that leftover steel forms with Fe3Si: 2 WO3 + 3 Fe15Si + 3 CaO -> 2 FeW + 43 Fe (steel) + 3 CaSiO3
		RMx.EAF.addRecipe(0, OMx.stacks(MT.WO3, 8*U, MTx.Fe3Si         , 12*U, MTx.CaO, 6*U), reductionTemp, OM.stack(MTx.FeW, 4*U), OM.stack(MT.Steel,  7*U), OM.stack(MTx.Slag, 15*U));
		RMx.EAF.addRecipe(0, OMx.stacks(MT.WO3, 8*U, MT.ElectricalSteel, 48*U, MTx.CaO, 6*U), reductionTemp, OM.stack(MTx.FeW, 4*U), OM.stack(MT.Steel, 43*U), OM.stack(MTx.Slag, 15*U));
		// Combined reduction without excess Fe: 3 WO3 + Fe3Si + CaO + 7 C -> 3 FeW + CaSiO3 + 7 CO
		// Must not need a higher temperature than the other two, or those would use up the WO3 first. At the same temperature, the recipe with the most ingredients is preferred.
		RMx.EAF.addRecipe(0, OMx.stacks(MT.WO3, 12*U, MTx.Fe3Si, 4*U, MTx.CaO, 2*U, MT.C, 7*U), reductionTemp, OM.stack(MTx.FeW, 6*U), OM.stack(MTx.Slag, 5*U), OM.stack(MT.CO, 7*2*U));

		// Carbothermic reduction with sponge iron: 10 WO3 + (8 Pig Iron + Fe2SiO4) + 30 C + CaO -> 10 FeW + CaSiO3 + 32 CO
		RMx.EAF.addRecipe(0, OMx.stacks(MT.WO3, 40*U, MTx.SpongeIron, 15*U, MTx.CaO, 2*U, MT.C, 30*U), reductionTemp, OM.stack(MTx.FeW, 20*U), OM.stack(MTx.Slag, 5*U), OM.stack(MT.CO, 32*2*U));

		// Direct smelting of tungstate ores. Like in the BF, the iron ores contain 3/5 U of SiO2 gangue per 2 Fe atoms, which turns into 1 U of slag with 2/5 U of CaO.
		// The tungstate ores contain the same amount per 6 U (1 W atom).
		// Ferberite has enough Fe by itself, only its gangue needs CaO: 5 FeWO4 + 20 C + CaO -> 5 FeW + CaSiO3 + 20 CO
		RMx.EAF.addRecipe(0, OMx.stacks(MT.OREMATS.Ferberite, 30*U, MT.C, 20*U, MTx.CaO, 2*U), reductionTemp, OM.stack(MTx.FeW, 10*U), OM.stack(MTx.Slag, 5*U), OM.stack(MT.CO, 20*2*U));

		// The others need added Fe, as metal, iron ore or sponge iron. {material, U, Fe atoms, O atoms, U of slag from the gangue, C atoms}
		// Iron ore turns into sponge iron (8 Pig Iron + Fe2SiO4) if it is heated together with C. The C content of its pig iron is rounded from 1.6 to 2.
		final Object[][] ironSources = {
				{MT.Steel, 1L, 1L, 0L, 0L, 0L}, {MT.Fe, 1L, 1L, 0L, 0L, 0L},
				{MTx.FeO, 4L, 2L, 2L, 1L, 0L}, {MT.Fe2O3, 5L, 2L, 3L, 1L, 0L}, {MT.OREMATS.Magnetite, 14L, 6L, 8L, 3L, 0L},
				{MTx.SpongeIron, 15L, 10L, 2L, 5L, 2L}
		};
		for (Object[] source : ironSources) {
			final OreDictMaterial iron = (OreDictMaterial)source[0];
			final long amount = (Long)source[1], fe = (Long)source[2];
			final long O = (Long)source[3]; // each O needs 1 more C
			final long ironSlag = (Long)source[4];
			final long extraC = O - (Long)source[5];

			// The gangue and some added SiO2 bind all of the CaO (as CaSiO3) and MnO (as Mn2SiO4). The added SiO2 is rounded to whole units to keep the recipes small.
			// Scheelite has 1 W per added Fe, so it needs 3 U of SiO2 per Fe, minus 3/5 U per U of slag from the gangue.
			final long silica = Math.round(3*fe - 0.6*(fe + ironSlag));

			// Scheelite: CaWO4 + Fe + 3 C + SiO2 -> FeW + CaSiO3 + 3 CO
			RMx.EAF.addRecipe(0, OMx.stacks(MT.OREMATS.Scheelite, 6*fe*U, iron, amount*U, MT.C, (3*fe+extraC)*U, MT.SiO2, silica*U), reductionTemp,
					OM.stack(MTx.FeW, 2*fe*U), OM.stack(MTx.Slag, 5*fe*U), OM.stack(MT.CO, (3*fe+O)*2*U));

			// Huebnerite: 2 MnWO4 + 2 Fe + 6 C + SiO2 -> 2 FeW + Mn2SiO4 + 6 CO
			final long mult = fe % 2 == 0 ? 1 : 2;
			final long mnSilica = Math.round((1.5*fe - 0.6*(fe + ironSlag)) * mult);
			RMx.EAF.addRecipe(0, OMx.stacks(MT.OREMATS.Huebnerite, 6*fe*mult*U, iron, amount*mult*U, MT.C, (3*fe+extraC)*mult*U, MT.SiO2, mnSilica*U), reductionTemp,
					OM.stack(MTx.FeW, 2*fe*mult*U), OM.stack(MTx.MnSlag, 7*fe*mult/2*U), OM.stack(MT.CO, (3*fe+O)*mult*2*U));

			// Wolframite: 2 FeMn(WO4)2 + 2 Fe + 14 C (+ SiO2) -> 4 FeW + Mn2SiO4 + 14 CO
			RMx.EAF.addRecipe(0, OMx.stacks(MTx.Wolframite, 12*fe*mult*U, iron, amount*mult*U, MT.C, (7*fe+extraC)*mult*U), reductionTemp,
					OM.stack(MTx.FeW, 4*fe*mult*U), OM.stack(MTx.MnSlag, 7*fe*mult/2*U), OM.stack(MT.CO, (7*fe+O)*mult*2*U));
		}
	}

	private void addFerromanganeseRecipes() {
		// Mn oxides are never reduced to pure Mn here (pure Mn is made electrolytically or metallothermically). Instead, they are co-reduced with
		// iron oxides into high-carbon ferromanganese (HCFM, Fe2Mn2C) or low-carbon ferromanganese (LCFM, FeMn), both with Fe:Mn = 1:1.
		// Like the other ores, the Mn ores contain 3/5 U of SiO2 gangue per 2 metal atoms, which turns into 1 U of slag (with 2/5 U of CaO), or 7/5 U of Mn slag (with 2/5 U of MnO).
		// - BF (fluxed): HCFM + normal slag, ~80% Fe and Mn recovery.
		// - EAF, discard slag method (fluxed with lime): FeMn directly + normal slag, ~80% Fe and Mn recovery.
		// - EAF, duplex slag method (no flux): the gangue silica binds MnO into Mn2SiO4 slag, so more Mn than Fe is needed to get HCFM.
		//   The slag is smelted again with iron (ore) into silicomanganese (Fe2Mn2Si), which reduces Mn and Fe oxides to LCFM or is alloyed into steel directly.

		// Note: MnO2 and MnO have a common divider of 1, so 1 U of them is one formula unit (1 Mn atom).

		// Mn-Fe minerals from iron ores and Mn oxides:
		// Fe3O4 + 3 MnO2 -> 3 FeMnO3 + O; Fe2O3 + 2 MnO2 -> 2 FeMnO3 + 3 O; Fe3O4 + 3 MnO + 2 O -> 3 FeMnO3; Fe2O3 + 2 MnO + O -> 2 FeMnO3
		RM.BurnMixer.addRecipeX(true, 16, 96, ST.array(dust.mat(MT.OREMATS.Magnetite, 7), dust.mat(MT.MnO2, 3), dust.mat(MT.C, 1)), ZL_FS, FL.array(MT.CO.gas(2*U, false)), dust.mat(MTx.Bixbyite, 15));
		RM.BurnMixer.addRecipeX(true, 16, 64, ST.array(dust.mat(MT.Fe2O3            , 5), dust.mat(MT.MnO2, 2), dust.mat(MT.C, 3)), ZL_FS, FL.array(MT.CO.gas(6*U, false)), dust.mat(MTx.Bixbyite, 10));
		RM.BurnMixer.addRecipe2(true, 16, 96, dust.mat(MT.OREMATS.Magnetite, 7), dust.mat(MTx.MnO, 3), FL.array(MT.O.gas(2*U, true)), ZL_FS, dust.mat(MTx.Bixbyite, 15));
		RM.BurnMixer.addRecipe2(true, 16, 64, dust.mat(MT.Fe2O3            , 5), dust.mat(MTx.MnO, 2), FL.array(MT.O.gas(  U, true)), ZL_FS, dust.mat(MTx.Bixbyite, 10));

		// BF: the charge is Fe10Mn10 (1:1); 2 Fe and 2 Mn are lost as FeO and MnO (not counted in the slag), leaving 4 HCFM (Fe8Mn8C4). 20 metal atoms -> 10 flux.
		// Bixbyite: 10 FeMnO3, as fluxed sinter or as ore + flux. 30 - 4 = 26 O removed.
		addBlastFurnaceRecipes(MTx.Bixbyite, 50, true, true, CALCITE_FLUXES, 10, MTx.Slag, 26, 4, MTx.HCFM.liquid(20*U, false));

		// EAF, discard slag method: FeMn directly. The gangue of 10 metal atoms (3 U of SiO2) and 2 U of CaO form 5 U of CaSiO3.
		// 1 in 5 of both the Fe and Mn is lost as FeO and MnO, which are not counted in the slag. The C removes the O of the reduced metals.
		final long discardTemp = 1500+C;
		// 5 FeMnO3 + CaO (+ SiO2) + 13 C -> 4 FeMn + CaSiO3 + 13 CO (+ FeO + MnO)
		RMx.EAF.addRecipe(0, OMx.stacks(MTx.Bixbyite , 25*U, MTx.CaO, 2*U, MT.C, 13*U), discardTemp, OM.stack(MTx.LCFM, 8*U), OM.stack(MTx.Slag, 5*U), OM.stack(MT.CO, 13*2*U));
		for (OreDictMaterial mn : new OreDictMaterial[] {MT.MnO2, MTx.MnO}) {
			final long o = (mn == MT.MnO2 ? 2 : 1); // O per Mn
			long O;
			// 5 FeO + 5 MnOx + CaO (+ SiO2) + C -> 4 FeMn + CaSiO3 + CO (+ FeO + MnO)
			O = 5 + 5*o - 2;
			RMx.EAF.addRecipe(0, OMx.stacks(MTx.FeO, 10*U, mn, 5*U, MTx.CaO, 2*U, MT.C, O*U), discardTemp, OM.stack(MTx.LCFM, 8*U), OM.stack(MTx.Slag, 5*U), OM.stack(MT.CO, O*2*U));
			// 5 Fe3O4 + 15 MnOx + 3 CaO (+ 3 SiO2) + C -> 12 FeMn + 3 CaSiO3 + CO (+ 3 FeO + 3 MnO)
			O = 20 + 15*o - 6;
			RMx.EAF.addRecipe(0, OMx.stacks(MT.OREMATS.Magnetite, 35*U, mn, 15*U, MTx.CaO, 6*U, MT.C, O*U), discardTemp, OM.stack(MTx.LCFM, 24*U), OM.stack(MTx.Slag, 15*U), OM.stack(MT.CO, O*2*U));
			// 5 Fe2O3 + 10 MnOx + 2 CaO (+ 2 SiO2) + C -> 8 FeMn + 2 CaSiO3 + CO (+ 2 FeO + 2 MnO)
			O = 15 + 10*o - 4;
			RMx.EAF.addRecipe(0, OMx.stacks(MT.Fe2O3, 25*U, mn, 10*U, MTx.CaO, 4*U, MT.C, O*U), discardTemp, OM.stack(MTx.LCFM, 16*U), OM.stack(MTx.Slag, 10*U), OM.stack(MT.CO, O*2*U));
		}

		// EAF, duplex slag method, step 1: HCFM (Fe2Mn2C) + Mn2SiO4. Without flux, every gangue SiO2 (1 per 10 metal atoms) binds two MnO.
		final long duplexTemp = 1500+C;
		for (OreDictMaterial mn : new OreDictMaterial[] {MT.MnO2, MTx.MnO}) {
			final long o = (mn == MT.MnO2 ? 2 : 1); // O per Mn
			long O;
			// Fe4Mn6 + SiO2 -> 2 HCFM + Mn2SiO4
			O = 12 + 2*o - 2;
			RMx.EAF.addRecipe(0, OMx.stacks(MTx.Bixbyite , 20*U, mn, 2*U, MT.C, (O+2)*U), duplexTemp, OM.stack(MTx.HCFM, 10*U), OM.stack(MTx.MnSlag, 7*U), OM.stack(MT.CO, O*2*U));
			O = 6 + 6*o - 2;
			RMx.EAF.addRecipe(0, OMx.stacks(MT.Fe2O3     , 10*U, mn, 6*U, MT.C, (O+2)*U), duplexTemp, OM.stack(MTx.HCFM, 10*U), OM.stack(MTx.MnSlag, 7*U), OM.stack(MT.CO, O*2*U));
			O = 4 + 6*o - 2;
			RMx.EAF.addRecipe(0, OMx.stacks(MTx.FeO      , 8 *U, mn, 6*U, MT.C, (O+2)*U), duplexTemp, OM.stack(MTx.HCFM, 10*U), OM.stack(MTx.MnSlag, 7*U), OM.stack(MT.CO, O*2*U));
			// Fe12Mn18 + 3 SiO2 -> 6 HCFM + 3 Mn2SiO4
			O = 16 + 18*o - 6;
			RMx.EAF.addRecipe(0, OMx.stacks(MT.OREMATS.Magnetite, 28*U, mn, 18*U, MT.C, (O+6)*U), duplexTemp, OM.stack(MTx.HCFM, 30*U), OM.stack(MTx.MnSlag, 21*U), OM.stack(MT.CO, O*2*U));
		}
		// Step 2: carbothermic reduction of the slag to silicomanganese, which has the same Mn:Si ratio. and Fe:Mn = 1:1.
		for (OreDictMaterial iron : new OreDictMaterial[] {MT.Steel, MT.Fe}) {
			// Mn2SiO4 + 2 Fe + 4 C -> Fe2Mn2Si + 4 CO
			RMx.EAF.addRecipe(0, OMx.stacks(MTx.MnSlag, 7*U, iron, 2*U, MT.C, 4*U), 1650+C, OM.stack(MTx.SiMn, 5*U), OM.stack(MT.CO, 4*2*U));
		}
		// Mn2SiO4 + 2 FeO + 6 C -> Fe2Mn2Si + 6 CO
		RMx.EAF.addRecipe(0, OMx.stacks(MTx.MnSlag, 7 *U, MTx.FeO             , 4 *U, MT.C, 6 *U), 1650+C, OM.stack(MTx.SiMn, 5 *U), OM.stack(MT.CO, 6*2*U));
		// Mn2SiO4 + Fe2O3 + 7 C -> Fe2Mn2Si + 7 CO
		RMx.EAF.addRecipe(0, OMx.stacks(MTx.MnSlag, 7 *U, MT.Fe2O3            , 5 *U, MT.C, 7 *U), 1650+C, OM.stack(MTx.SiMn, 5 *U), OM.stack(MT.CO, 7*2*U));
		// 3 Mn2SiO4 + 2 Fe3O4 + 20 C -> 3 Fe2Mn2Si + 20 CO
		RMx.EAF.addRecipe(0, OMx.stacks(MTx.MnSlag, 21*U, MT.OREMATS.Magnetite, 14*U, MT.C, 20*U), 1650+C, OM.stack(MTx.SiMn, 15*U), OM.stack(MT.CO, 20*2*U));
		// Iron ore turns into sponge iron if it is heated together with C, its silicate needs lime:
		// 5 Mn2SiO4 + (8 Pig Iron + Fe2SiO4) + 20 C + CaO -> 5 Fe2Mn2Si + CaSiO3 + 22 CO
		RMx.EAF.addRecipe(0, OMx.stacks(MTx.MnSlag, 35*U, MTx.SpongeIron      , 15*U, MT.C, 20*U, MTx.CaO, 2*U), 1650+C, OM.stack(MTx.SiMn, 25*U), OM.stack(MTx.Slag, 5*U), OM.stack(MT.CO, 22*2*U));

		// Step 3: silicothermic reduction of Mn and Fe oxides to LCFM. The Si is oxidised and bound by lime, the small amount of gangue in the ores is ignored.
		final Object[][] silicothermic = {
				{MTx.Bixbyite, 10L, null                , 0L , 3L, 16L}, // 2 FeMnO3           + 3 Fe2Mn2Si + 3 CaO ->  8 FeMn + 3 CaSiO3
				{MTx.MnO     , 1L , MTx.FeO             , 2L , 1L, 6L }, //   MnO  +   FeO     +   Fe2Mn2Si +   CaO ->  3 FeMn +   CaSiO3
				{MT.MnO2     , 2L , MTx.FeO             , 4L , 3L, 16L}, // 2 MnO2 + 2 FeO     + 3 Fe2Mn2Si + 3 CaO ->  8 FeMn + 3 CaSiO3
				{MTx.MnO     , 4L , MT.Fe2O3            , 10L, 5L, 28L}, // 4 MnO  + 2 Fe2O3   + 5 Fe2Mn2Si + 5 CaO -> 14 FeMn + 5 CaSiO3
				{MT.MnO2     , 4L , MT.Fe2O3            , 10L, 7L, 36L}, // 4 MnO2 + 2 Fe2O3   + 7 Fe2Mn2Si + 7 CaO -> 18 FeMn + 7 CaSiO3
				{MTx.MnO     , 6L , MT.OREMATS.Magnetite, 14L, 7L, 40L}, // 6 MnO  + 2 Fe3O4   + 7 Fe2Mn2Si + 7 CaO -> 20 FeMn + 7 CaSiO3
				{MT.MnO2     , 3L , MT.OREMATS.Magnetite, 7L , 5L, 26L}, // 3 MnO2 +   Fe3O4   + 5 Fe2Mn2Si + 5 CaO -> 13 FeMn + 5 CaSiO3
		};
		for (Object[] row : silicothermic) {
			final OreDictMaterial mnOxide = (OreDictMaterial)row[0], feOxide = (OreDictMaterial)row[2];
			final long mnAmount = (Long)row[1], feAmount = (Long)row[3], si = (Long)row[4], lcfm = (Long)row[5];
			final OreDictMaterialStack[] charge = feOxide == null
					? OMx.stacks(MTx.SiMn, 5*si*U, mnOxide, mnAmount*U)
					: OMx.stacks(MTx.SiMn, 5*si*U, mnOxide, mnAmount*U, feOxide, feAmount*U);
			RMx.Thermite.addRecipe(0, si, Code.concatArrays(charge, OMx.stacks(MTx.CaO , 2*si*U)), 600, OM.stack(MTx.LCFM, lcfm*U), OM.stack(MTx.Slag, 5*si*U));
			RMx.Thermite.addRecipe(0, si, Code.concatArrays(charge, OMx.stacks(MT.CaCO3, 5*si*U)), 600, OM.stack(MTx.LCFM, lcfm*U), OM.stack(MTx.Slag, 5*si*U), OM.stack(MT.CO2, 3*si*U));
		}

		// Decarburisation of HCFM. Pure Mn can't be made this way. Some of the Fe and Mn is oxidised as well and lost: 1 in 6 in the Bessemer (like for pig iron), 1 in 10 in the BOF.
		RMx.Bessemer.addRecipe(0, 6, OMx.stacks(MTx.HCFM, 15*U, MT.Air, 9*U), MTx.HCFM.mMeltingPoint, OM.stack(MTx.LCFM, 10*U));
		RMx.BOF.addRecipe(0, 10, OMx.stacks(MTx.HCFM, 25*U, MT.O, 7*U), MTx.HCFM.mMeltingPoint, OM.stack(MTx.LCFM, 18*U), OM.stack(MT.CO, 5*2*U)); // 5 Fe2Mn2C + 7 O -> 9 FeMn + 5 CO (+ FeO + MnO)
	}

	private void addOverrideRecipes() {
		// T1 sintering oven, added here instead of in addMTEs because the fireclay crucible only gets its item data after gt6 init
		CR.shaped(MTEx.gt6xMTEReg.getItem(MTEx.IDs.Sintering1.get()), CR.DEF_REV_NCC, "wUh", "PMP", "BCB", 'M', casingMachineDouble.dat(MT.DATA.Heat_T[1]),'C', plateDouble.dat(ANY.Cu), 'P', plate.dat(MTx.RefractoryCeramic), 'B', Blocks.brick_block, 'U', MTEx.gt6xMTEReg.getItem(MTEx.IDs.Crucibles.get()+12));

		RM.Centrifuge.addRecipe0(true, 64, 16, new long[]{9640, 100, 100, 100, 100, 100}, FL.Sluice.make(100), FL.Water.make(50), dustTiny.mat(MT.Stone, 1), dustTiny.mat(MT.Cu, 2), dustTiny.mat(MT.OREMATS.Cassiterite, 1), dustTiny.mat(MTx.ZnO, 1), dustTiny.mat(MTx.Sb2O3, 2), dustTiny.mat(MT.OREMATS.Chromite, 3));
		RM.MagneticSeparator.addRecipe1(true, 16, 16, new long[]{9640, 72, 72, 72, 72, 72}, dustTiny.mat(MT.SluiceSand, 1), dustTiny.mat(MT.Stone, 1), dustTiny.mat(MT.Fe2O3, 5), dustTiny.mat(MT.Nd, 1), dustTiny.mat(MT.OREMATS.Garnierite, 1), dustTiny.mat(MTx.Co3O4, 2), dustTiny.mat(MT.MnO2, 1));
		RM.MagneticSeparator.addRecipe1(true, 16, 36, new long[]{9640, 162, 162, 162, 162, 162}, dustSmall.mat(MT.SluiceSand, 1), dustSmall.mat(MT.Stone, 1), dustTiny.mat(MT.Fe2O3, 5), dustTiny.mat(MT.Nd, 1), dustTiny.mat(MT.OREMATS.Garnierite, 1), dustTiny.mat(MTx.Co3O4, 2), dustTiny.mat(MT.MnO2, 1));
		RM.MagneticSeparator.addRecipe1(true, 16, 144, new long[]{9640, 648, 648, 648, 648, 648}, dust.mat(MT.SluiceSand, 1), dust.mat(MT.Stone, 1), dustTiny.mat(MT.Fe2O3, 5), dustTiny.mat(MT.Nd, 1), dustTiny.mat(MT.OREMATS.Garnierite, 1), dustTiny.mat(MTx.Co3O4, 2), dustTiny.mat(MT.MnO2, 1));
		RM.MagneticSeparator.addRecipe1(true, 16, 1296, new long[]{9640, 5832, 5832, 5832, 5832, 5832}, blockDust.mat(MT.SluiceSand, 1), dust.mat(MT.Stone, 9), dustTiny.mat(MT.Fe2O3, 5), dustTiny.mat(MT.Nd, 1), dustTiny.mat(MT.OREMATS.Garnierite, 1), dustTiny.mat(MTx.Co3O4, 2), dustTiny.mat(MT.MnO2, 1));

		// Copper anode sludge: M2X (M = Cu, Pb, Bi, Ag, Au, Pt; X = Se, Te (O, S, As, Sb, Ba, SO4: mostly ignored))
		for (FluidStack water : FL.waters(3000)) {
			RM.Electrolyzer.addRecipe1(true, 64, 64, new long[]{10000, 150}, ST.tag(1), FL.array(MT.BlueVitriol.liquid(6 * U, true), water), FL.array(MT.H2SO4.liquid(7 * U, true), MT.O.gas(U, false)), OM.dust(MT.Cu), dustTiny.mat(MTx.CuAnodeSludge, 9));
			RM.Bath.addRecipe1(true, 16, 48, new long[]{4000, 2500, 2000, 1000, 300, 200}, dust.mat(MTx.CuAnodeSludgeRoast, 4), water, MTx.Na2TeSeO3Solution.liquid(6 * U, false), dustTiny.mat(MT.Cu, 9), dustTiny.mat(MTx.PbO, 9), dustTiny.mat(MTx.Bi2O3, 9), dustTiny.mat(MT.Ag, 9), dustTiny.mat(MT.Au, 9), dustTiny.mat(MT.PlatinumGroupSludge, 9));
			RM.Mixer.addRecipe1(true, 16, 32, dust.mat(MTx.TeO2, 1), FL.array(MT.SO2.gas(6 * U, true), FL.mul(water, 2)), MT.H2SO4.liquid(14 * U, false), dust.mat(MT.Te, 1));
		}
		RM.BurnMixer.addRecipeX(true, 16, 48, ST.array(dust.mat(MTx.CuAnodeSludge, 3), dust.mat(MT.Na2CO3, 6)), MT.O.gas(2*U, true), MT.CO2.gas(3*U, false), dust.mat(MTx.CuAnodeSludgeRoast, 8));
		RM.Mixer.addRecipe1(true, 16, 168, ST.tag(0), FL.array(MTx.Na2TeSeO3Solution.liquid(24*U, true), MT.H2SO4.liquid(14*U, true)), MTx.Na2SO4H2SeO3Solution.liquid(35*U, false), dust.mat(MTx.TeO2, 1));
		RM.Mixer.addRecipe1(true, 16, 280, ST.tag(0), FL.array(MTx.Na2SO4H2SeO3Solution.liquid(35*U, true), MT.SO2.gas(6*U, true)), MTx.NaHSO4Solution.liquid(40*U, false), OM.dust(MT.Se));

		// Roasting
		for (String tOxygen : FluidsGT.OXYGEN)
			if (FL.exists(tOxygen)) {
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Realgar), FL.make(tOxygen, 1750), MT.SO2.gas(3 * U2, false), OM.dust(MTx.As2O3, 5 * U4));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Stibnite), FL.make(tOxygen, 1800), MT.SO2.gas(9 * U5, false), OM.dust(MTx.Sb2O3, U));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Tetrahedrite), FL.make(tOxygen, 1125), MT.SO2.gas(9 * U8, false), OM.dust(MT.Cu, 3 * U8), OM.dust(MTx.Sb2O3, 5 * U16), OM.dust(MT.Fe2O3, 5 * U16));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Arsenopyrite), FL.make(tOxygen, 1667), MT.SO2.gas(3 * U3, false), OM.dust(MT.Fe2O3, 5 * U6), OM.dust(MTx.As2O3, 5 * U6));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Sphalerite), FL.make(tOxygen, 1500), MT.SO2.gas(3 * U2, false), OM.dust(MTx.ZnO, U2));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MTx.CdS), FL.make(tOxygen, 1500), MT.SO2.gas(3 * U2, false), OM.dust(MTx.CdO, U2));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Sphalerite), FL.make(tOxygen, 1500), MT.SO2.gas(3 * U2, false), OM.dust(MTx.ZnO, U2));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Molybdenite), FL.make(tOxygen, 2334), MTx.MoS2RoastingGas.gas(6 * U3, false), OM.dust(MTx.MoO3, 4 * U3));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Pentlandite), FL.make(tOxygen, 1471), MT.SO2.gas(24 * U17, false), OM.dust(MT.OREMATS.Garnierite, 9 * U17));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Cobaltite), FL.make(tOxygen, 1611), MT.SO2.gas(3 * U3, false), OM.dust(MTx.Co3O4, 7 * U9), OM.dust(MTx.As2O3, 5 * U6));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Galena), FL.make(tOxygen, 875), MT.SO2.gas(6 * U8, false), OM.dust(MT.Ag, 3 * U8), OM.dust(MTx.PbO, 3 * U8));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Cooperite), FL.make(tOxygen, 500), MT.SO2.gas(3 * U6, false), OM.dust(MT.PlatinumGroupSludge, 4 * U6), OM.dust(MT.OREMATS.Garnierite, U6));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Stannite), FL.make(tOxygen, 1313), MT.SO2.gas(12 * U8, false), OM.dust(MT.Cu, 2 * U8), OM.dust(MT.OREMATS.Cassiterite, U8), OM.dust(MT.Fe2O3, 5 * U16));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Kesterite), FL.make(tOxygen, 1250), MT.SO2.gas(12 * U8, false), OM.dust(MT.Cu, 2 * U8), OM.dust(MTx.ZnO, U8), OM.dust(MT.OREMATS.Cassiterite, U8));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Cinnabar), FL.make(tOxygen, 1500), MT.SO2.gas(3 * U2, false), OM.dust(MTx.HgO, U));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MTx.FeS), FL.make(tOxygen, 1083), MT.SO2.gas(3 * U2, false), OM.dust(MT.Fe2O3, 5 * U4));
				RM.Roasting.addRecipe1(true, 16, 512, OP.dust.mat(MT.OREMATS.Magnetite          , 7), FL.make(tOxygen, 500), NF, OM.dust(MT.Fe2O3, 15*U2));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.Se), FL.make(tOxygen, 2000), NF, OM.dust(MTx.SeO2, U));
				RM.Roasting.addRecipe1(true, 16, 512, OM.dust(MT.OREMATS.Sperrylite), FL.make(tOxygen, 1000), NF, OM.dust(MT.Pt, U3), OM.dust(MTx.As2O3, 5*U3));
			}

		final long[] tChances = new long[]{8000, 8000, 8000};

		for (String tAir : FluidsGT.AIR) {
			if (FL.exists(tAir)) {
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Realgar), FL.make(tAir, 4000), MT.SO2.gas(3 * U2, false), OM.dust(MTx.As2O3, 5 * U4));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Stibnite), FL.make(tAir, 6000), MT.SO2.gas(9 * U5, false), OM.dust(MTx.Sb2O3, U));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Tetrahedrite), FL.make(tAir, 4000), MT.SO2.gas(9 * U8, false), OM.dust(MT.Cu, 3 * U8), OM.dust(MTx.Sb2O3, 5 * U16), OM.dust(MT.Fe2O3, 5 * U16));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Arsenopyrite), FL.make(tAir, 4000), MT.SO2.gas(3 * U3, false), OM.dust(MT.Fe2O3, 5 * U6), OM.dust(MTx.As2O3, 5 * U6));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Sphalerite), FL.make(tAir, 4000), MT.SO2.gas(3 * U2, false), OM.dust(MTx.ZnO, U2));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Molybdenite), FL.make(tAir, 6000), MT.SO2.gas(6 * U3, false), OM.dust(MTx.MoO3, 4 * U3));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Pentlandite), FL.make(tAir, 4000), MT.SO2.gas(24 * U17, false), OM.dust(MT.OREMATS.Garnierite, 9 * U17));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Cobaltite), FL.make(tAir, 4000), MT.SO2.gas(3 * U3, false), OM.dust(MTx.Co3O4, 7 * U9), OM.dust(MTx.As2O3, 5 * U6));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Galena), FL.make(tAir, 2000), MT.SO2.gas(6 * U8, false), OM.dust(MT.Ag, 3 * U8), OM.dust(MTx.PbO, 3 * U8));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Cooperite), FL.make(tAir, 2000), MT.SO2.gas(3 * U6, false), OM.dust(MT.PlatinumGroupSludge, 4 * U6), OM.dust(MT.OREMATS.Garnierite, U6));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Stannite), FL.make(tAir, 5000), MT.SO2.gas(12 * U8, false), OM.dust(MT.Cu, 2 * U8), OM.dust(MT.OREMATS.Cassiterite, U8), OM.dust(MT.Fe2O3, 5 * U16));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Kesterite), FL.make(tAir, 4000), MT.SO2.gas(12 * U8, false), OM.dust(MT.Cu, 2 * U8), OM.dust(MTx.ZnO, U8), OM.dust(MT.OREMATS.Cassiterite, U8));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Cinnabar), FL.make(tAir, 4000), MT.SO2.gas(3 * U2, false), OM.dust(MTx.HgO, U));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MTx.FeS), FL.make(tAir, 4000), MT.SO2.gas(3 * U2, false), OM.dust(MT.Fe2O3, 5 * U4));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OP.dust.mat(MT.OREMATS.Magnetite, 7), FL.make(tAir, 2000), NF, OM.dust(MT.Fe2O3, 15 * U2));
				RM.Roasting.addRecipe1(true, 16, 512, tChances, OM.dust(MT.OREMATS.Sperrylite), FL.make(tAir, 1000), NF, OM.dust(MT.Pt, U3), OM.dust(MTx.As2O3, 5*U3));
			}
		}

		// Advanced Bayer
		// 2*Bauxite is interpreted as AlO(OH), so the equation is AlO(OH) + (Na,K)OH -> (Na,K)AlO2 + H2O
		RM.Autoclave.addRecipe2(true,  0, 1500, OP.dust     .mat(MT.OREMATS.Bauxite, 1), OP.dustSmall.mat(MT.KOH , 6), FL.Steam.make(48000), FL.DistW.make(300+ 750), OP.dust.mat(MT.KAlO2 , 2), crushedCentrifuged.mat(MTx.RedMud, 1));
		RM.Autoclave.addRecipe2(true,  0, 1500, OP.dustSmall.mat(MT.OREMATS.Bauxite, 4), OP.dustSmall.mat(MT.KOH , 6), FL.Steam.make(48000), FL.DistW.make(300+ 750), OP.dust.mat(MT.KAlO2 , 2), crushedCentrifuged.mat(MTx.RedMud, 1));
		RM.Autoclave.addRecipe2(true,  0, 1500, OP.dustTiny .mat(MT.OREMATS.Bauxite, 9), OP.dustSmall.mat(MT.KOH , 6), FL.Steam.make(48000), FL.DistW.make(300+ 750), OP.dust.mat(MT.KAlO2 , 2), crushedCentrifuged.mat(MTx.RedMud, 1));
		RM.Autoclave.addRecipe2(true,  0, 3000, OP.dust     .mat(MT.OREMATS.Bauxite, 2), OP.dust     .mat(MT.KOH , 3), FL.Steam.make(96000), FL.DistW.make(600+1500), OP.dust.mat(MT.KAlO2 , 4), crushedCentrifuged.mat(MTx.RedMud, 1));
		RM.Autoclave.addRecipe2(true,  0, 3000, OP.dustSmall.mat(MT.OREMATS.Bauxite, 8), OP.dust     .mat(MT.KOH , 3), FL.Steam.make(96000), FL.DistW.make(600+1500), OP.dust.mat(MT.KAlO2 , 4), crushedCentrifuged.mat(MTx.RedMud, 1));
		RM.Autoclave.addRecipe2(true,  0, 3000, OP.dustTiny .mat(MT.OREMATS.Bauxite,18), OP.dust     .mat(MT.KOH , 3), FL.Steam.make(96000), FL.DistW.make(600+1500), OP.dust.mat(MT.KAlO2 , 4), crushedCentrifuged.mat(MTx.RedMud, 1));
		RM.Autoclave.addRecipe2(true,  0, 1500, OP.dust     .mat(MT.OREMATS.Bauxite, 1), OP.dustSmall.mat(MT.NaOH, 6), FL.Steam.make(48000), FL.DistW.make(300+ 750), OP.dust.mat(MT.NaAlO2, 2), crushedCentrifuged.mat(MTx.RedMud, 1));
		RM.Autoclave.addRecipe2(true,  0, 1500, OP.dustSmall.mat(MT.OREMATS.Bauxite, 4), OP.dustSmall.mat(MT.NaOH, 6), FL.Steam.make(48000), FL.DistW.make(300+ 750), OP.dust.mat(MT.NaAlO2, 2), crushedCentrifuged.mat(MTx.RedMud, 1));
		RM.Autoclave.addRecipe2(true,  0, 1500, OP.dustTiny .mat(MT.OREMATS.Bauxite, 9), OP.dustSmall.mat(MT.NaOH, 6), FL.Steam.make(48000), FL.DistW.make(300+ 750), OP.dust.mat(MT.NaAlO2, 2), crushedCentrifuged.mat(MTx.RedMud, 1));
		RM.Autoclave.addRecipe2(true,  0, 3000, OP.dust     .mat(MT.OREMATS.Bauxite, 2), OP.dust     .mat(MT.NaOH, 3), FL.Steam.make(96000), FL.DistW.make(600+1500), OP.dust.mat(MT.NaAlO2, 4), crushedCentrifuged.mat(MTx.RedMud, 1));
		RM.Autoclave.addRecipe2(true,  0, 3000, OP.dustSmall.mat(MT.OREMATS.Bauxite, 8), OP.dust     .mat(MT.NaOH, 3), FL.Steam.make(96000), FL.DistW.make(600+1500), OP.dust.mat(MT.NaAlO2, 4), crushedCentrifuged.mat(MTx.RedMud, 1));
		RM.Autoclave.addRecipe2(true,  0, 3000, OP.dustTiny .mat(MT.OREMATS.Bauxite,18), OP.dust     .mat(MT.NaOH, 3), FL.Steam.make(96000), FL.DistW.make(600+1500), OP.dust.mat(MT.NaAlO2, 4), crushedCentrifuged.mat(MTx.RedMud, 1));

		RM.Bath.addRecipe1(true, 0, 512, dust.mat(MT.NaAlO2, 12), FL.array(MT.HF.gas(12*U, true)), FL.array(MT.Na3AlF6.liquid(10*U, false), MT.H2O.liquid(9*U, false)), dust.mat(MT.Al2O3, 5));
		for (FluidStack water : FL.waters(3000)) {
			RM.Bath.addRecipe1(true, 0, 2048, OP.dust.mat(MT.KAlO2, 4), FL.mul(water, 2), NF, OP.dust.mat(MT.AlO3H3, 4), OP.dust.mat(MT.AlO3H3, 3), OP.dust.mat(MT.KOH, 3));
			RM.Bath.addRecipe1(true, 0, 2048, OP.dust.mat(MT.NaAlO2, 4), FL.mul(water, 3), MTx.BayerLiquor.liquid(6 * U, false), OP.dust.mat(MT.AlO3H3, 7));
		}

		for (OreDictMaterial mat : new OreDictMaterial[] {MT.Zn, MT.OREMATS.Sphalerite, MT.OREMATS.Smithsonite, MTx.ZnO}) {
			RM.Bath.addRecipe1(true, 0,  256, new long[] {10000, 5000, 5000, 5000, 5000, 5000}, crushedPurified    .mat(mat, 1), MT.H2SO4.liquid(7*U2, true), MTx.ZnLeachingSolution.fluid(9*U2, false), crushedCentrifuged.mat(mat, 1), crushedCentrifugedTiny.mat(MTx.ZRR, 2), crushedCentrifugedTiny.mat(MTx.ZRR, 2), crushedCentrifugedTiny.mat(MTx.ZRR, 2), crushedCentrifugedTiny.mat(MTx.ZRR, 2), crushedCentrifugedTiny.mat(MTx.ZRR, 2));
			RM.Bath.addRecipe1(true, 0,  256, new long[] {10000, 5000, 5000, 5000, 5000, 5000}, crushedPurifiedTiny.mat(mat, 9), MT.H2SO4.liquid(7*U2, true), MTx.ZnLeachingSolution.fluid(9*U2, false), crushedCentrifuged.mat(mat, 1), crushedCentrifugedTiny.mat(MTx.ZRR, 2), crushedCentrifugedTiny.mat(MTx.ZRR, 2), crushedCentrifugedTiny.mat(MTx.ZRR, 2), crushedCentrifugedTiny.mat(MTx.ZRR, 2), crushedCentrifugedTiny.mat(MTx.ZRR, 2));
		}

		if (IL.PFAA_Sands.exists()) {
			RM.Sifting          .addRecipe1(true, 16, 144, new long[]{7500, 5000, 2500, 2500, 2500}, IL.PFAA_Sands.getWithMeta(1, 0), dust.mat(MT.STONES.Basalt , 4), dust.mat(MT.RedSand, 4), nugget.mat(MT.Au, 8), nugget.mat(MT.Cu, 16), nugget.mat(MT.OREMATS.Garnierite, 4));
			RM.MagneticSeparator.addRecipe1(true, 16, 144, new long[]{7500, 5000, 2500, 2500, 2500}, IL.PFAA_Sands.getWithMeta(1, 0), dust.mat(MT.STONES.Basalt , 4), dust.mat(MT.RedSand, 8), dustTiny.mat(MT.Au, 16), dustTiny.mat(MT.Cu, 8), dustTiny.mat(MT.OREMATS.Garnierite, 8));
			RM.Centrifuge       .addRecipe1(true, 16, 288, new long[]{7500, 5000, 2500, 2500, 2500}, IL.PFAA_Sands.getWithMeta(1, 0), dust.mat(MT.STONES.Basalt , 8), dust.mat(MT.RedSand, 4), dustTiny.mat(MT.V2O5, 16), dustTiny.mat(MT.Cu, 8), dustTiny.mat(MT.OREMATS.Garnierite, 4));
			RM.Sifting          .addRecipe1(true, 16, 144, new long[]{7500, 5000, 2500, 2500, 2500}, IL.PFAA_Sands.getWithMeta(1, 3), dust.mat(MT.STONES.Granite, 4), dust.mat(MT.RedSand, 4), nugget.mat(MT.Ag, 8), nugget.mat(MTx.PbO, 16), nugget.mat(MTx.Co3O4, 9));
			RM.MagneticSeparator.addRecipe1(true, 16, 144, new long[]{7500, 5000, 2500, 2500, 2500}, IL.PFAA_Sands.getWithMeta(1, 3), dust.mat(MT.STONES.Granite, 4), dust.mat(MT.RedSand, 8), dustTiny.mat(MT.Ag, 16), dustTiny.mat(MTx.PbO, 8), dustTiny.mat(MTx.Co3O4, 18));
			RM.Centrifuge       .addRecipe1(true, 16, 288, new long[]{7500, 5000, 2500, 2500, 2500}, IL.PFAA_Sands.getWithMeta(1, 3), dust.mat(MT.STONES.Granite, 8), dust.mat(MT.RedSand, 4), dustTiny.mat(MT.V2O5, 16), dustTiny.mat(MTx.PbO, 8), dustTiny.mat(MTx.Co3O4, 9));
		}
		if (IL.TROPIC_Sand_Black.exists()) {
			RM.Sifting          .addRecipe1(true, 16, 144, new long[]{7500, 5000, 2500, 2500, 2500}, IL.TROPIC_Sand_Black.get(1), dust.mat(MT.STONES.Basalt, 3), dust.mat(MTx.Ironsand, 3), nugget.mat(MT.RoseGold, 8), nugget.mat(MT.OREMATS.Garnierite, 3));
			RM.MagneticSeparator.addRecipe1(true, 16, 144, new long[]{7500, 5000, 2500, 2500, 2500}, IL.TROPIC_Sand_Black.get(1), dust.mat(MT.STONES.Basalt, 3), dust.mat(MTx.Ironsand, 6), dustTiny.mat(MT.OREMATS.Ferrovanadium, 12), dustTiny.mat(MT.RoseGold, 15), dustTiny.mat(MT.OREMATS.Garnierite, 6));
			RM.Centrifuge       .addRecipe1(true, 16, 288, new long[]{7500, 5000, 2500, 2500, 2500}, IL.TROPIC_Sand_Black.get(1), dust.mat(MT.STONES.Basalt, 6), dust.mat(MTx.Ironsand, 3), dustTiny.mat(MT.RoseGold, 15), dustTiny.mat(MT.Cu, 6), dustTiny.mat(MT.OREMATS.Garnierite, 3));
		}
	}

	/**
	 * Removes all material handlers that have the material as output (or input), and disables the recipes they already added.
	 * @return the prefix condition of the removed handlers, or null if there were none
	 */
	private static ICondition<?> removeMaterialHandlers(Recipe.RecipeMap map, OreDictMaterial mat, boolean asOutput) {
		ICondition<?> condition = null;
		Iterator<IRecipeMapHandler> it = map.mRecipeMapHandlers.iterator();
		while (it.hasNext()) {
			IRecipeMapHandler handler = it.next();
			if (!(handler instanceof RecipeMapHandlerMaterial)) continue;
			if (UT.Reflection.getFieldContent(handler, asOutput ? "mOutputMaterial" : "mInputMaterial") == mat) {
				condition = (ICondition<?>) UT.Reflection.getFieldContent(handler, "mCondition");
				it.remove();
			}
		}
		// handlers add their recipes on demand, so some may exist already
		for (Recipe r : map.mRecipeList) {
			ItemStack[] stacks = asOutput ? r.mOutputs : r.mInputs;
			OreDictItemData data = stacks.length > 0 ? OM.anydata(stacks[0]) : null;
			if (data != null && data.mMaterial != null && data.mMaterial.mMaterial == mat) r.mEnabled = false;
		}
		if (condition == null) Log.LOG.warn("Failed to find the {} recipe handlers in {}", mat.mNameInternal, map.mNameInternal);
		return condition;
	}

	/** Magnetic steel is made from and turned back into electrical steel instead of regular steel */
	private void changeMagneticSteelRecipes() {
		ICondition<?> polarizer  = removeMaterialHandlers(RM.Polarizer , MT.SteelMagnetic, true);
		ICondition<?> generifier = removeMaterialHandlers(RM.Generifier, MT.SteelMagnetic, false);
		ICondition<?> condition = generifier != null ? generifier : polarizer;
		if (condition == null) return;
		RM.Polarizer .add(new RecipeMapHandlerMaterial(MT.ElectricalSteel, NF, 16, 144, NF, MT.SteelMagnetic  , NI, true, condition));
		RM.Generifier.add(new RecipeMapHandlerMaterial(MT.SteelMagnetic  , NF, 0 , 1  , NF, MT.ElectricalSteel, NI, true, condition));
	}

	/** Galvanized steel is made from HSLA instead of any regular steel */
	private void changeGalvanizedSteelRecipes() {
		if (!galvanizedSteelNeedsHSLA()) return;
		ICondition<?> condition = removeMaterialHandlers(RM.Bath, MT.SteelGalvanized, true);
		if (condition == null) return;
		RM.Bath.add(new RecipeMapHandlerMaterial(MT.HSLA, MT.Zn.liquid(U9, true), 0, 144, NF, MT.SteelGalvanized, NI, true, condition));
	}

	private void changeRecipes() {
		changeMagneticSteelRecipes();
		changeGalvanizedSteelRecipes();

		for (Recipe r : RM.Mixer.mRecipeList) {
			if (r.mFluidOutputs.length >= 1 && (
					r.mFluidOutputs[0].getFluid().getName().equals("molten.stainlesssteel") ||
					r.mFluidOutputs[0].getFluid().getName().equals("molten.tungstensteel") ||
					r.mFluidOutputs[0].getFluid().getName().equals("molten.hssg") ||
					r.mFluidOutputs[0].getFluid().getName().equals("molten.hsse") ||
					r.mFluidOutputs[0].getFluid().getName().equals("molten.hsss") ||
					r.mFluidOutputs[0].getFluid().getName().equals("molten.arseniccopper") ||
					r.mFluidOutputs[0].getFluid().getName().equals("molten.arsenicbronze")
			)) {
				r.mEnabled = false;
			} else if (r.mFluidInputs.length == 1 && r.mOutputs.length == 1 && (
					(r.mFluidInputs[0].getFluid().getName().equals("chlorine") && r.mOutputs[0].isItemEqual(dust.mat(MT.FeCl3, 4)) && r.mFluidOutputs.length == 0) ||
							(r.mFluidInputs[0].getFluid().getName().equals("hydrochloricacid") && r.mOutputs[0].isItemEqual(dust.mat(MT.FeCl2, 3)) && r.mFluidOutputs.length == 1 && r.mFluidOutputs[0].getFluid().getName().equals("hydrogen"))
			)) { // fixes infinite silica from Fe -> FeCl2/FeCl3 -> Fe2O3 -> Fe + slag
				r.mEnabled = false;
			} else if (r.mFluidInputs.length > 1 && r.mFluidInputs[0].getFluid().getName().equals("molten.pigiron")) {
				r.mEnabled = false;
			}
		}

		// Mixing arsenic alloys using vapour instead of liquid arsenic
		mix("molten.copper"        ,  3, "molten.tin", 1, "vapor.arsenic",  8, "molten.arsenicbronze",  5);
		mix("molten.annealedcopper",  3, "molten.tin", 1, "vapor.arsenic",  8, "molten.arsenicbronze",  5);
		mix("molten.bronze"        ,  4, "vapor.arsenic",  8, "molten.arsenicbronze",  5);
		mix("molten.copper"        ,  4, "vapor.arsenic",  8, "molten.arseniccopper",  5);
		mix("molten.annealedcopper",  4, "vapor.arsenic",  8, "molten.arseniccopper",  5);

		for (Recipe r : RM.Centrifuge.mRecipeList) {
			if (r.mInputs.length == 1 && r.mInputs[0].isItemEqual(dust.mat(MT.DarkAsh, 2))) {
				r.mEnabled = false;
			}
		}

		List<String> disableElectrolysisFluids = Arrays.asList(MT.GrayVitriol.mLiquid.getUnlocalizedName(), MT.GreenVitriol.mLiquid.getUnlocalizedName(), MT.PinkVitriol.mLiquid.getUnlocalizedName(), MT.BlackVitriol.mLiquid.getUnlocalizedName());

		for (Recipe r : RM.Electrolyzer.mRecipeList) {
			if (r.mFluidInputs.length > 1) {
				for (FluidStack input : r.mFluidInputs) {
					if (disableElectrolysisFluids.contains(input.getUnlocalizedName()))
						r.mEnabled = false;
				}
			}
		}

		for (FluidStack water : FL.waters(3000)) {
			RM.Electrolyzer.addRecipe2(true, 64, 128, dust.mat(MTx.NH4SO4, 7), dust.mat(MTx.SeO2, 1), FL.array(MT.GrayVitriol.liquid(6 * U, true), water), FL.array(MT.H2SO4.liquid(14 * U, false), MT.NH3.gas(2 * U, false), MT.O.gas(3 * U, false)), dust.mat(MT.Mn, 1), dust.mat(MT.Se, 1));
			RM.Electrolyzer.addRecipe1(true, 64, 128, dust.mat(MTx.CdSO4, 6), FL.array(water), FL.array(MT.H2SO4.liquid(7 * U, false), MT.O.gas(U, false)), dust.mat(MT.Cd, 1));
		}
		RM.Electrolyzer.addRecipe1(true, 64, 128, dust.mat(MTx.SeO2, 1), FL.array(MT.GrayVitriol.liquid(6 * U, true), MTx.NH4SO4Solution.liquid(10*U, true)), FL.array(MT.H2SO4.liquid(14 * U, false), MT.NH3.gas(2 * U, false), MT.O.gas(3 * U, false)), dust.mat(MT.Mn, 1), dust.mat(MT.Se, 1));

		Recipe x = RM.Centrifuge.findRecipe(null, null, true, Long.MAX_VALUE, null, ZL_FS, OM.dust(MT.OREMATS.Cinnabar)); if (x != null) x.mEnabled = false;

		// Black sands are separated into their components from dust instead
		for (Recipe.RecipeMap map : new Recipe.RecipeMap[] {RM.Sifting, RM.MagneticSeparator, RM.Centrifuge}) {
			for (Recipe r : map.mRecipeList) {
				if (r.mInputs.length == 1 && r.mInputs[0] != null && ST.block(r.mInputs[0].getItem()) == BlocksGT.Sands)
					r.mEnabled = false;
			}
		}

		// Hints
		for (Recipe r : RM.DidYouKnow.mRecipeList) {
			if (r.mOutputs.length >= 1 && r.mOutputs[0] != null && (
					r.mOutputs[0].isItemEqual(dust.mat(MT.Steel, 1)) ||
							r.mOutputs[0].isItemEqual(IL.Bottle_Mercury.get(1))
			))
				r.mEnabled = false;
			else if (r.mOutputs.length >= 2 && r.mOutputs[1] != null && r.mOutputs[1].isItemEqual(dust.mat(MT.OREMATS.BasalticMineralSand, 1)))
				r.mEnabled = false;
		}

		RM.DidYouKnow.addFakeRecipe(false, ST.array(
				  ST.make(BlocksGT.Sands, 1, 0, "Black Sand can be found at Rivers")
				, ST.make(BlocksGT.Sands, 1, 1, "Black Sand can be found at Rivers")
				, ST.make(BlocksGT.Sands, 1, 2, "Black Sand can be found at Rivers")
				,         blockDust.mat(MT.OREMATS.Cassiterite   , 1)
				,         blockDust.mat(MT.OREMATS.GarnetSand    , 1)
				,         blockDust.mat(MT.OREMATS.GlauconiteSand, 1)
		), ST.array(
				  ST.make(dust.mat(MTx.Ironsand                  , 9), "Remember Dust Blocks can be crafted into 9 Dust. Use a Magnetic Separator to extract the Magnetite")
				, ST.make(dust.mat(MT.OREMATS.BasalticMineralSand, 9), "Remember Dust Blocks can be crafted into 9 Dust. Use a Magnetic Separator to extract the Magnetite")
				, ST.make(dust.mat(MT.OREMATS.GraniticMineralSand, 9), "Remember Dust Blocks can be crafted into 9 Dust. Use a Magnetic Separator to extract the Magnetite")
				, ST.make(dust.mat(MT.OREMATS.Cassiterite        , 9), "Remember Dust Blocks can be crafted into 9 Dust")
				, ST.make(dust.mat(MT.OREMATS.GarnetSand         , 9), "Remember Dust Blocks can be crafted into 9 Dust")
				, ST.make(dust.mat(MT.OREMATS.GlauconiteSand     , 9), "Remember Dust Blocks can be crafted into 9 Dust")
		), null, ZL_LONG, ZL_FS, ZL_FS, 0, 0, 0);

		RM.DidYouKnow.addFakeRecipe(false, ST.array(
				ST.make(dust.mat(MT.Fe2O3, 5), "Throw some Iron Ore into a crucible.")
				, ST.make(gem.mat(MT.Charcoal, 6), "Add some coke.")
				, IL.Ceramic_Crucible.getWithName(1, "Heat up the crucible using a burning box and wait until it all turns into sponge iron")
				, ST.make(scrapGt.mat(MTx.SpongeIron, 1), "Get the bloom out with a shovel")
				, ST.make(MTEx.gt6MTEReg.getItem(32028), "Get rid of slag and excess carbon by hammering the sponge iron scrap on any anvil to make wrought iron")
		), ST.array(nugget.mat(MT.WroughtIron, 1), ingot.mat(MT.WroughtIron, 1), plate.mat(MT.WroughtIron, 1), scrapGt.mat(MTx.FerrousSlag, 1), stick.mat(MT.WroughtIron, 1), gearGtSmall.mat(MT.WroughtIron, 1)), null, ZL_LONG, ZL_FS, ZL_FS, 0, 0, 0);

		RM.DidYouKnow.addFakeRecipe(false, ST.array(
				ST.make(ingot.mat(MT.PigIron, 1), "Throw some Pig Iron into a crucible. Do not forget to leave space for air!")
				, ST.make(dust.mat(MT.Dolomite, 1), "Add some lime and magnesia or dolomite.")
				, ST.make(MTEx.gt6MTEReg.getItem(1199), "Heat up the crucible using a Burning Box")
				, ST.make(MTEx.gt6MTEReg.getItem(1302), "Point a running engine into the crucible to blow air")
				, ILx.Fireclay_Crucible.getWithName(1, "Wait until it all turns into Steel and pour it into a mold")
				, ST.make(MTEx.gt6xMTEReg.getItem(MTEx.IDs.BOF.get()), "Build a Basic Oxygen Converter or Electric Arc Furnace if you want this process to be more efficient")
		), ST.array(dust.mat(MT.Steel, 1), ingot.mat(MT.Steel, 1), plate.mat(MT.Steel, 1), scrapGt.mat(MT.Steel, 1), stick.mat(MT.Steel, 1), gearGt.mat(MT.Steel, 1)), null, ZL_LONG, ZL_FS, ZL_FS, 0, 0, 0);

		RM.DidYouKnow.addFakeRecipe(false, ST.array(
				ST.make(dust.mat(MT.OREMATS.Cinnabar, 3), "Throw three units of Cinnabar into a crucible")
				, ST.make(dust.mat(MTx.HgO, 2), "Or two units of Mercuric Oxide produced by roasting the cinnabar first!")
				, IL.Ceramic_Crucible.getWithName(1, "Wait until it melts into Mercury")
				, IL.Bottle_Empty.getWithName(1, "Rightclick the crucible with an empty bottle")
				, ST.make(MTEx.gt6MTEReg.getItem(1199), "Heat up the crucible using a Burning Box")
				, ST.make(Blocks.redstone_ore, 1, 0, "Using a Club to mine vanilla Redstone Ore gives Cinnabar")
		), ST.array(IL.Bottle_Mercury.get(1), ST.make(ingot.mat(MT.Hg, 1), "Pouring this into molds only works with additional cooling!"), ST.make(nugget.mat(MT.Hg, 1), "Pouring this into molds only works with additional cooling!")), null, ZL_LONG, FL.array(MT.Hg.liquid(1, true)), FL.array(MT.Hg.liquid(1, true)), 0, 0, 0);
	}

	private void overrideWorldgen() {
		HashSet<String> toDisable = new HashSet<>(Arrays.asList(
				"ore.small.zinc",
				"ore.small.tin",
				"ore.small.lead",
				"ore.large.lead",
				"ore.large.nickel"
		));

		for (WorldgenObject obj : CS.ORE_OVERWORLD) {
			if (toDisable.contains(obj.mName)) {
				obj.mEnabled = false;
			}
		}

		new WorldgenOresLarge("ore.large.siderite"     , true, true, 30, 60, 30, 5, 16, MT.MgCO3                        , MT.OREMATS.Smithsonite         , MTx.MnCO3                      , MTx.FeCO3             , ORE_OVERWORLD, ORE_A97, ORE_ENVM, ORE_CW2_AquaCavern, ORE_CW2_Caveland, ORE_CW2_Cavenia, ORE_CW2_Cavern, ORE_CW2_Caveworld, ORE_EREBUS, ORE_ATUM, ORE_BETWEENLANDS, ORE_MARS, ORE_PLANETS);
		new WorldgenOresLarge("ore.large.galena2"      , true, true, 30, 60, 40, 5, 16, MT.OREMATS.Galena               , MT.OREMATS.Galena              , MT.Ag                          , MT.OREMATS.Galena     , ORE_OVERWORLD, ORE_A97, ORE_ENVM, ORE_CW2_AquaCavern, ORE_CW2_Caveland, ORE_CW2_Cavenia, ORE_CW2_Cavern, ORE_CW2_Caveworld, ORE_EREBUS, ORE_ATUM, ORE_BETWEENLANDS, ORE_MARS, ORE_PLANETS);
		new WorldgenOresLarge("ore.large.nickel2"      , true, true, 10, 40, 40, 3, 16, MT.OREMATS.Garnierite           , MT.OREMATS.Garnierite          , MT.OREMATS.Cobaltite           , MT.OREMATS.Pentlandite, ORE_OVERWORLD, ORE_A97, ORE_ENVM, ORE_CW2_AquaCavern, ORE_CW2_Caveland, ORE_CW2_Cavenia, ORE_CW2_Cavern, ORE_CW2_Caveworld, ORE_EREBUS, ORE_ATUM, ORE_BETWEENLANDS, ORE_MARS);
		new WorldgenOresLarge("ore.large.magnetite"    , true, true, 10, 40, 40, 4, 16, MT.OREMATS.Magnetite            , MT.OREMATS.Magnetite           , MT.OREMATS.Ferrovanadium       , MT.OREMATS.Ilmenite   , ORE_OVERWORLD, ORE_A97, ORE_ENVM, ORE_CW2_AquaCavern, ORE_CW2_Caveland, ORE_CW2_Cavenia, ORE_CW2_Cavern, ORE_CW2_Caveworld, ORE_EREBUS, ORE_ATUM, ORE_BETWEENLANDS, ORE_MARS);
		new WorldgenOresLarge("ore.large.graphite2"    , true, true, 50, 80, 80, 6, 32, MT.Coal                         , MT.Coal                        , MT.Graphite                    , MT.Graphite           , ORE_OVERWORLD, ORE_A97, ORE_ENVM, ORE_CW2_AquaCavern, ORE_CW2_Caveland, ORE_CW2_Cavenia, ORE_CW2_Cavern, ORE_CW2_Caveworld, ORE_EREBUS, ORE_ATUM);
	}
}
