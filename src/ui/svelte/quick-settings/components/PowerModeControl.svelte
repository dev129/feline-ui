<script lang="ts">
  // Feline UI: a slider for the Windows power mode (Settings > System > Power > Power mode)
  import { invoke, SeelenCommand } from "@seelen-ui/lib";
  import { Icon } from "libs/ui/svelte/components/Icon";
  import { state } from "../state.svelte";

  const LABELS = ["Best power efficiency", "Balanced", "Best performance"];
  const ICONS = ["IoLeaf", "IoSpeedometerOutline", "IoSpeedometer"];

  function levelOf(mode: string): number {
    if (mode === "BatterySaver" || mode === "BetterBattery") return 0;
    if (mode === "HighPerformance" || mode === "MaxPerformance" || mode === "GameMode") return 2;
    return 1;
  }

  let level = $state(levelOf(state.powerMode as string));
  let error = $state("");
  $effect(() => {
    level = levelOf(state.powerMode as string);
  });
  const saver = $derived((state.powerMode as string) === "BatterySaver");

  async function change(next: number) {
    level = next;
    error = "";
    try {
      await invoke(SeelenCommand.SetPowerMode, { level: next });
    } catch (e) {
      error = "Windows didn't allow this power mode here";
      console.error(e);
    }
  }
</script>

<span class="quick-settings-label">Power mode: {saver ? "Battery saver is on" : LABELS[level]}</span>
<div class="quick-settings-item feline-power-mode">
  <button data-skin="transparent" title={LABELS[level]}>
    <Icon iconName={ICONS[level]} />
  </button>
  <input
    type="range"
    data-skin="flat"
    min={0}
    max={2}
    step={1}
    value={level}
    list="feline-power-steps"
    aria-label="Power mode"
    oninput={(e) => change(Number(e.currentTarget.value))}
  />
  <datalist id="feline-power-steps"><option value="0"></option><option value="1"></option><option value="2"></option></datalist>
</div>
<div class="feline-power-ends"><span>Battery</span><span>Balanced</span><span>Speed</span></div>
{#if error}<span class="quick-settings-label">{error}</span>{/if}

<style>
  .feline-power-ends {
    display: flex;
    justify-content: space-between;
    font-size: 11px;
    opacity: 0.7;
    padding: 0 6px 0 40px;
    margin-top: -4px;
  }
</style>
