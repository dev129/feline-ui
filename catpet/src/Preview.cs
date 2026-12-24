using System;
using System.Drawing;
using System.Drawing.Imaging;
using System.IO;

namespace CatPet
{
    /// `CatPet.exe --preview <folder>`: writes PNGs of the cat (for the README and website).
    static class Preview
    {
        public static int Run(string dir)
        {
            Directory.CreateDirectory(dir);
            void Save(string name, Bitmap b) { using (b) b.Save(Path.Combine(dir, name + ".png"), ImageFormat.Png); }
            Save("cat-santa", CatForm.Preview("Orange Tabby", 6, Fr.Sit, 0, Accessory.SantaHat, Want.None));
            Save("cat-hungry", CatForm.Preview("Black", 6, Fr.Meow, 0, Accessory.None, Want.Food, bubble: "Food? :3"));
            Save("cat-play", CatForm.Preview("Calico", 6, Fr.Sit, 1, Accessory.None, Want.Play, bubble: "Play? :3"));
            Save("cat-sleep", CatForm.Preview("Grey Tabby", 6, Fr.Sleep0, 0, Accessory.None, Want.None));
            Save("cat-diwali", CatForm.Preview("Indian Street Cat", 6, Fr.Sit, 0, Accessory.Diya, Want.None));
            Save("cat-party", CatForm.Preview("White", 6, Fr.Sit, 1, Accessory.PartyHat, Want.None));
            Save("cat-crown", CatForm.Preview("Siamese", 6, Fr.Sit, 0, Accessory.Crown, Want.None));
            Save("cat-holi", CatForm.Preview("White", 6, Fr.Sit, 0, Accessory.ColourSplash, Want.None));
            var pip = new Bitmap(12 * 8, 8 * 8); using (var g = Graphics.FromImage(pip)) Overlays.Mouse(g, 0, 0, 8, false, 0); Save("pip", pip);
            Console.WriteLine("preview written to " + dir);
            return 0;
        }
    }
}
