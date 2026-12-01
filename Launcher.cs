using System;
using System.Diagnostics;
using System.IO;
using System.Reflection;
using System.Windows.Forms;

namespace WindTycoonLauncher {
    static class Program {
        [STAThread]
        static void Main() {
            try {
                string baseDir = AppDomain.CurrentDomain.BaseDirectory;
                string jarPath = null;
                string appData = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
                string versionDir = Path.Combine(appData, "WindTycoon", Assembly.GetExecutingAssembly().ManifestModule.ModuleVersionId.ToString("N"));
                string embeddedJarPath = Path.Combine(versionDir, "WindTycoon.jar");

                using (Stream embeddedJar = Assembly.GetExecutingAssembly().GetManifestResourceStream("WindTycoon.jar")) {
                    if (embeddedJar != null) {
                        Directory.CreateDirectory(versionDir);
                        if (!File.Exists(embeddedJarPath)) {
                            using (FileStream output = File.Create(embeddedJarPath)) {
                                embeddedJar.CopyTo(output);
                            }
                        }
                        jarPath = embeddedJarPath;
                    }
                }

                if (jarPath == null) {
                    string[] candidates = {
                        Path.Combine(baseDir, "WindTycoonApp.jar"),
                        Path.Combine(baseDir, "WindTycoon.jar"),
                        Path.Combine(baseDir, "app", "WindTycoonApp.jar"),
                        Path.Combine(baseDir, "app", "WindTycoon.jar")
                    };
                    foreach (string candidate in candidates) {
                        if (File.Exists(candidate)) {
                            jarPath = candidate;
                            break;
                        }
                    }
                }

                if (jarPath == null) {
                    MessageBox.Show("The game files are missing from this launcher.",
                                    "Wind Turbine Tycoon", MessageBoxButtons.OK, MessageBoxIcon.Error);
                    return;
                }

                string javaBin = Path.Combine(baseDir, "runtime", "bin", "javaw.exe");
                if (!File.Exists(javaBin)) javaBin = "javaw.exe";

                ProcessStartInfo psi = new ProcessStartInfo();
                psi.FileName = javaBin;
                psi.Arguments = "-jar \"" + jarPath + "\"";
                psi.WorkingDirectory = baseDir;
                psi.UseShellExecute = false;
                psi.CreateNoWindow = true;

                try {
                    Process.Start(psi);
                } catch (Exception) {
                    psi.FileName = "java.exe";
                    psi.CreateNoWindow = false;
                    try {
                        Process.Start(psi);
                    } catch (Exception ex2) {
                        MessageBox.Show("Java 17 or 21 is required to run the game. Install Java from adoptium.net.\n\n" + ex2.Message,
                                        "Java required", MessageBoxButtons.OK, MessageBoxIcon.Warning);
                    }
                }
            } catch (Exception ex) {
                MessageBox.Show("Could not start the game: " + ex.Message,
                                "Wind Turbine Tycoon", MessageBoxButtons.OK, MessageBoxIcon.Error);
            }
        }
    }
}
