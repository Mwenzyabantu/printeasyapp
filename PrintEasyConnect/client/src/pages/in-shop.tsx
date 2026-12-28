import { useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Card, CardContent } from "@/components/ui/card";
import { QrCode, Wifi, Smartphone, ArrowRight, Check } from "lucide-react";
import { motion } from "framer-motion";

export default function InShop() {
  const [code, setCode] = useState("");
  const [isConnected, setIsConnected] = useState(false);
  const [isScanning, setIsScanning] = useState(false);

  const handleConnect = () => {
    if (!code) return;
    setIsScanning(true);
    setTimeout(() => {
      setIsScanning(false);
      setIsConnected(true);
    }, 2000);
  };

  return (
    <div className="max-w-md mx-auto py-8 space-y-8">
      <div className="text-center space-y-2">
        <h1 className="text-3xl font-display font-bold">Print In-Shop</h1>
        <p className="text-muted-foreground">Connect directly to a printer near you.</p>
      </div>

      {!isConnected ? (
        <div className="space-y-6">
          <Card className="border-2 border-primary/20 overflow-hidden">
            <CardContent className="p-12 flex flex-col items-center justify-center bg-gradient-to-b from-primary/5 to-transparent space-y-6">
              <div className="relative">
                 <motion.div 
                   animate={{ scale: [1, 1.05, 1] }}
                   transition={{ repeat: Infinity, duration: 2 }}
                   className="w-48 h-48 bg-white rounded-2xl p-4 shadow-xl flex items-center justify-center"
                 >
                   <QrCode className="w-full h-full text-primary" />
                 </motion.div>
                 {isScanning && (
                   <motion.div 
                     initial={{ top: 0 }}
                     animate={{ top: "100%" }}
                     transition={{ repeat: Infinity, duration: 1.5, ease: "linear" }}
                     className="absolute left-0 right-0 h-1 bg-red-500 shadow-[0_0_10px_rgba(239,68,68,0.5)]"
                   />
                 )}
              </div>
              <p className="font-medium text-sm text-primary">Scan QR Code at the counter</p>
            </CardContent>
          </Card>
          
          <div className="relative">
            <div className="absolute inset-0 flex items-center">
              <span className="w-full border-t" />
            </div>
            <div className="relative flex justify-center text-xs uppercase">
              <span className="bg-background px-2 text-muted-foreground">Or enter code</span>
            </div>
          </div>

          <div className="flex gap-2">
            <Input 
              placeholder="Enter 6-digit Shop Code" 
              className="text-center tracking-widest text-lg h-12 font-mono uppercase"
              maxLength={6}
              value={code}
              onChange={(e) => setCode(e.target.value)}
            />
            <Button size="lg" onClick={handleConnect} disabled={code.length < 3 || isScanning}>
              {isScanning ? "Connecting..." : <ArrowRight />}
            </Button>
          </div>
        </div>
      ) : (
        <motion.div 
          initial={{ opacity: 0, scale: 0.9 }}
          animate={{ opacity: 1, scale: 1 }}
          className="space-y-6"
        >
          <Card className="bg-green-50 border-green-200">
            <CardContent className="p-8 text-center space-y-4">
              <div className="w-20 h-20 bg-green-100 rounded-full flex items-center justify-center mx-auto text-green-600">
                <Check className="w-10 h-10" />
              </div>
              <div>
                <h2 className="text-2xl font-bold text-green-900">Connected!</h2>
                <p className="text-green-700">You are linked to <span className="font-semibold">City Copy Center - Printer #04</span></p>
              </div>
            </CardContent>
          </Card>

          <div className="grid grid-cols-2 gap-4">
            <Button className="h-32 flex flex-col gap-3 text-lg bg-white text-foreground hover:bg-primary/5 border-2 border-transparent hover:border-primary shadow-sm">
               <Smartphone className="w-8 h-8 text-primary" />
               Send File from Phone
            </Button>
            <Button className="h-32 flex flex-col gap-3 text-lg bg-white text-foreground hover:bg-primary/5 border-2 border-transparent hover:border-primary shadow-sm">
               <Wifi className="w-8 h-8 text-primary" />
               Browse Web
            </Button>
          </div>
          
          <Button 
            variant="ghost" 
            className="w-full text-muted-foreground hover:text-destructive"
            onClick={() => { setIsConnected(false); setCode(""); }}
          >
            Disconnect
          </Button>
        </motion.div>
      )}
    </div>
  );
}
