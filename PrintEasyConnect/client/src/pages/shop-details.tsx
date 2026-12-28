import { useState, useEffect } from "react";
import { useRoute, useLocation } from "wouter";
import { MOCK_SHOPS, Shop } from "@/lib/mock-data";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { Slider } from "@/components/ui/slider";
import { Switch } from "@/components/ui/switch";
import { Label } from "@/components/ui/label";
import { Checkbox } from "@/components/ui/checkbox";
import { RadioGroup, RadioGroupItem } from "@/components/ui/radio-group";
import { useToast } from "@/hooks/use-toast";
import { 
  FileUp, ArrowLeft, Printer, FileText, CheckCircle2, 
  Clock, Truck, MapPin, ShieldCheck, AlertCircle, Loader2 
} from "lucide-react";
import { motion, AnimatePresence } from "framer-motion";

export default function ShopDetails() {
  const [match, params] = useRoute("/shop/:id");
  const [location, setLocation] = useLocation();
  const { toast } = useToast();
  const shop = MOCK_SHOPS.find((s) => s.id === params?.id);

  // Order State
  const [file, setFile] = useState<File | null>(null);
  const [isAnalyzing, setIsAnalyzing] = useState(false);
  const [orderStep, setOrderStep] = useState<"upload" | "config" | "review" | "success">("upload");
  
  // Analysis Result Mock
  const [analysis, setAnalysis] = useState({ total: 0, color: 0, bw: 0 });
  
  // Configuration State
  const [copies, setCopies] = useState(1);
  const [finishing, setFinishing] = useState({
    binding: false,
    staple: false,
    lamination: false,
    hole_punch: false,
  });
  const [deliveryMethod, setDeliveryMethod] = useState<"pickup" | "delivery">("pickup");
  const [urgency, setUrgency] = useState<"standard" | "express" | "urgent">("standard");

  if (!shop) return <div>Shop not found</div>;

  // --- Pricing Engine Logic (Client-Side Simulation) ---
  const calculateTotal = () => {
    if (!shop) return 0;
    
    // 1. Printing Cost
    const printingCost = (analysis.color * shop.priceColor + analysis.bw * shop.priceBW) * copies;
    
    // 2. Finishing Cost
    let finishingCost = 0;
    if (finishing.binding) finishingCost += shop.services.binding * copies;
    if (finishing.staple) finishingCost += shop.services.staple * copies;
    if (finishing.lamination) finishingCost += shop.services.lamination * analysis.total * copies; // Per page usually? assuming per doc for simplicity or per page
    if (finishing.hole_punch) finishingCost += shop.services.hole_punch * copies;

    // 3. Delivery Cost (Exponential Falloff Mock)
    let deliveryFee = 0;
    if (deliveryMethod === "delivery") {
      // Simple mock: Base + (Distance * 2)
      deliveryFee = shop.deliveryBaseRate + (shop.distance * 2);
    }

    // 4. Rush Multiplier
    const subtotal = printingCost + finishingCost + deliveryFee;
    const multiplier = shop.rushMultipliers[urgency];
    
    return subtotal * multiplier;
  };

  const total = calculateTotal();

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    if (e.target.files && e.target.files[0]) {
      setFile(e.target.files[0]);
      setIsAnalyzing(true);
      
      // Simulate "Auto-Analysis"
      setTimeout(() => {
        setIsAnalyzing(false);
        // Mock result: 10 pages, 2 color, 8 B&W
        setAnalysis({ total: 10, color: 2, bw: 8 });
        setOrderStep("config");
        toast({
          title: "Analysis Complete",
          description: "Detected 10 pages (2 Color, 8 B&W).",
        });
      }, 1500);
    }
  };

  const handleSubmitOrder = () => {
    setOrderStep("success");
    toast({
      title: "Order Requested",
      description: "Shop will review and confirm the final quote.",
    });
  };

  return (
    <div className="max-w-6xl mx-auto space-y-6 pb-12">
      <Button variant="ghost" onClick={() => setLocation("/")} className="pl-0 hover:bg-transparent hover:text-primary">
        <ArrowLeft className="w-4 h-4 mr-2" /> Back to Shops
      </Button>

      <div className="grid lg:grid-cols-3 gap-8">
        {/* Main Workflow Area */}
        <div className="lg:col-span-2 space-y-6">
          {/* Shop Header */}
          <div className="flex items-start gap-6 p-6 bg-white rounded-2xl border shadow-sm">
            <div className="w-20 h-20 rounded-xl overflow-hidden shadow-sm shrink-0 bg-slate-100">
              <img src={shop.imageUrl} alt={shop.name} className="w-full h-full object-cover" />
            </div>
            <div>
              <h1 className="text-2xl font-display font-bold">{shop.name}</h1>
              <p className="text-muted-foreground flex items-center gap-2">
                <MapPin className="w-3 h-3" /> {shop.location} • {shop.distance}km
              </p>
              <div className="flex items-center gap-3 mt-2 text-sm">
                <span className="px-2 py-0.5 rounded-full bg-green-100 text-green-700 font-medium text-xs">Verified Shop</span>
                <span className="text-yellow-500 font-bold">★ {shop.rating}</span>
              </div>
            </div>
          </div>

          {/* Steps */}
          <div className="bg-white rounded-2xl border shadow-sm min-h-[500px] p-8">
            <AnimatePresence mode="wait">
              {/* STEP 1: UPLOAD & ANALYSIS */}
              {orderStep === "upload" && (
                <motion.div 
                  key="upload"
                  initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
                  className="h-full flex flex-col items-center justify-center space-y-6 py-12"
                >
                  {isAnalyzing ? (
                    <div className="text-center space-y-4">
                      <Loader2 className="w-12 h-12 text-primary animate-spin mx-auto" />
                      <h3 className="text-lg font-medium">Analyzing Document...</h3>
                      <p className="text-muted-foreground text-sm">Detecting pages, color, and layout</p>
                    </div>
                  ) : (
                    <div className="border-2 border-dashed border-slate-200 rounded-2xl p-12 text-center space-y-4 hover:bg-slate-50 transition-colors cursor-pointer relative w-full max-w-lg mx-auto">
                      <input 
                        type="file" 
                        className="absolute inset-0 w-full h-full opacity-0 cursor-pointer"
                        onChange={handleFileChange}
                        accept=".pdf,.doc,.docx"
                      />
                      <div className="w-16 h-16 bg-primary/10 text-primary rounded-full flex items-center justify-center mx-auto">
                        <FileUp className="w-8 h-8" />
                      </div>
                      <div>
                        <h3 className="text-lg font-semibold">Upload Document</h3>
                        <p className="text-muted-foreground text-sm">PDF, DOCX up to 25MB</p>
                        <p className="text-xs text-slate-400 mt-2">Files are sandboxed & auto-deleted after printing</p>
                      </div>
                    </div>
                  )}
                </motion.div>
              )}

              {/* STEP 2: CONFIGURATION */}
              {orderStep === "config" && (
                <motion.div
                  key="config"
                  initial={{ opacity: 0, x: 20 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -20 }}
                  className="space-y-8"
                >
                  <div className="flex items-center justify-between border-b pb-4">
                    <h2 className="text-xl font-display font-bold">Print Settings</h2>
                    <Button variant="ghost" size="sm" onClick={() => setOrderStep("upload")}>Change File</Button>
                  </div>

                  {/* Analysis Summary */}
                  <div className="bg-slate-50 p-4 rounded-lg border border-slate-100 flex items-center justify-between">
                    <div className="flex items-center gap-3">
                      <FileText className="w-5 h-5 text-primary" />
                      <div>
                        <p className="font-medium text-sm">{file?.name}</p>
                        <p className="text-xs text-muted-foreground">
                          {analysis.total} Pages ({analysis.color} Color, {analysis.bw} B&W)
                        </p>
                      </div>
                    </div>
                    <div className="text-right">
                      <span className="text-xs bg-blue-100 text-blue-700 px-2 py-1 rounded">Auto-Detected</span>
                    </div>
                  </div>

                  {/* Copies */}
                  <div className="space-y-4">
                    <div className="flex justify-between">
                      <Label className="text-base">Copies</Label>
                      <span className="font-mono font-bold">{copies}</span>
                    </div>
                    <Slider value={[copies]} onValueChange={(v) => setCopies(v[0])} max={50} step={1} min={1} />
                  </div>

                  {/* Finishing Options */}
                  <div className="space-y-4">
                    <Label className="text-base">Finishing Services</Label>
                    <div className="grid grid-cols-2 gap-4">
                      <label className="flex items-center space-x-3 p-3 border rounded-lg cursor-pointer hover:bg-slate-50">
                        <Checkbox checked={finishing.staple} onCheckedChange={(c) => setFinishing(p => ({...p, staple: !!c}))} />
                        <span className="flex-1 text-sm">Staple</span>
                        <span className="text-xs text-muted-foreground">+K{shop.services.staple}</span>
                      </label>
                      <label className="flex items-center space-x-3 p-3 border rounded-lg cursor-pointer hover:bg-slate-50">
                        <Checkbox checked={finishing.binding} onCheckedChange={(c) => setFinishing(p => ({...p, binding: !!c}))} />
                        <span className="flex-1 text-sm">Binding</span>
                        <span className="text-xs text-muted-foreground">+K{shop.services.binding}</span>
                      </label>
                      <label className="flex items-center space-x-3 p-3 border rounded-lg cursor-pointer hover:bg-slate-50">
                        <Checkbox checked={finishing.lamination} onCheckedChange={(c) => setFinishing(p => ({...p, lamination: !!c}))} />
                        <span className="flex-1 text-sm">Lamination</span>
                        <span className="text-xs text-muted-foreground">+K{shop.services.lamination}</span>
                      </label>
                      <label className="flex items-center space-x-3 p-3 border rounded-lg cursor-pointer hover:bg-slate-50">
                        <Checkbox checked={finishing.hole_punch} onCheckedChange={(c) => setFinishing(p => ({...p, hole_punch: !!c}))} />
                        <span className="flex-1 text-sm">Hole Punch</span>
                        <span className="text-xs text-muted-foreground">+K{shop.services.hole_punch}</span>
                      </label>
                    </div>
                  </div>

                  {/* Delivery Method */}
                  <div className="space-y-4">
                    <Label className="text-base">Collection Method</Label>
                    <RadioGroup value={deliveryMethod} onValueChange={(v: any) => setDeliveryMethod(v)} className="grid grid-cols-2 gap-4">
                      <Label htmlFor="pickup" className={`flex flex-col items-center justify-center p-4 border-2 rounded-xl cursor-pointer hover:bg-slate-50 ${deliveryMethod === 'pickup' ? 'border-primary bg-primary/5' : 'border-muted'}`}>
                        <RadioGroupItem value="pickup" id="pickup" className="sr-only" />
                        <div className="p-2 bg-white rounded-full mb-2 shadow-sm"><Printer className="w-5 h-5" /></div>
                        <span className="font-semibold">Shop Pickup</span>
                        <span className="text-xs text-muted-foreground mt-1">Free</span>
                      </Label>
                      <Label htmlFor="delivery" className={`flex flex-col items-center justify-center p-4 border-2 rounded-xl cursor-pointer hover:bg-slate-50 ${deliveryMethod === 'delivery' ? 'border-primary bg-primary/5' : 'border-muted'}`}>
                        <RadioGroupItem value="delivery" id="delivery" className="sr-only" />
                        <div className="p-2 bg-white rounded-full mb-2 shadow-sm"><Truck className="w-5 h-5" /></div>
                        <span className="font-semibold">Delivery</span>
                        <span className="text-xs text-muted-foreground mt-1">From K{shop.deliveryBaseRate}</span>
                      </Label>
                    </RadioGroup>
                  </div>

                  {/* Urgency */}
                  <div className="space-y-4">
                    <Label className="text-base">Urgency</Label>
                    <div className="grid grid-cols-3 gap-2">
                      {(['standard', 'express', 'urgent'] as const).map((tier) => (
                        <button
                          key={tier}
                          onClick={() => setUrgency(tier)}
                          className={`p-2 text-sm rounded-lg border transition-all capitalize ${
                            urgency === tier 
                              ? 'bg-slate-900 text-white border-slate-900' 
                              : 'bg-white text-slate-600 border-slate-200 hover:border-slate-300'
                          }`}
                        >
                          {tier} {tier !== 'standard' && `(x${shop.rushMultipliers[tier]})`}
                        </button>
                      ))}
                    </div>
                  </div>

                  <Button className="w-full h-12 text-lg mt-8" onClick={() => setOrderStep("review")}>
                    Review Order
                  </Button>
                </motion.div>
              )}

              {/* STEP 3: REVIEW */}
              {orderStep === "review" && (
                <motion.div
                   key="review"
                   initial={{ opacity: 0, x: 20 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -20 }}
                   className="space-y-6"
                >
                  <div className="text-center space-y-2">
                    <h2 className="text-2xl font-display font-bold">Review Request</h2>
                    <p className="text-muted-foreground">Shop will confirm the final price.</p>
                  </div>

                  <div className="bg-slate-50 p-6 rounded-xl space-y-4 border">
                    <div className="flex justify-between text-sm">
                      <span className="text-muted-foreground">Printing ({analysis.total}pgs x {copies})</span>
                      <span>K{((analysis.color * shop.priceColor + analysis.bw * shop.priceBW) * copies).toFixed(2)}</span>
                    </div>
                    <div className="flex justify-between text-sm">
                      <span className="text-muted-foreground">Finishing Services</span>
                      <span>K{(total - ((analysis.color * shop.priceColor + analysis.bw * shop.priceBW) * copies) - (deliveryMethod === 'delivery' ? (shop.deliveryBaseRate + shop.distance * 2) : 0)).toFixed(2)}</span>
                    </div>
                    {deliveryMethod === 'delivery' && (
                      <div className="flex justify-between text-sm">
                        <span className="text-muted-foreground">Delivery ({shop.distance}km)</span>
                        <span>K{(shop.deliveryBaseRate + shop.distance * 2).toFixed(2)}</span>
                      </div>
                    )}
                    <div className="pt-4 border-t flex justify-between items-end">
                      <span className="font-bold">Estimated Total</span>
                      <div className="text-right">
                        <span className="text-2xl font-bold text-primary">K{total.toFixed(2)}</span>
                        <p className="text-xs text-muted-foreground">Funds held in Escrow until completion</p>
                      </div>
                    </div>
                  </div>

                  <div className="flex gap-4">
                    <Button variant="outline" className="flex-1" onClick={() => setOrderStep("config")}>Back</Button>
                    <Button className="flex-1" onClick={handleSubmitOrder}>Submit Request</Button>
                  </div>
                </motion.div>
              )}

              {/* SUCCESS STATE */}
              {orderStep === "success" && (
                <motion.div
                  key="success"
                  initial={{ opacity: 0, scale: 0.9 }} animate={{ opacity: 1, scale: 1 }}
                  className="text-center py-12 space-y-6"
                >
                  <div className="w-24 h-24 bg-green-100 text-green-600 rounded-full flex items-center justify-center mx-auto">
                    <CheckCircle2 className="w-12 h-12" />
                  </div>
                  <div>
                    <h2 className="text-3xl font-display font-bold">Request Sent!</h2>
                    <p className="text-muted-foreground max-w-md mx-auto mt-2">
                      {shop.name} has received your request. You will be notified when they send a final quote.
                    </p>
                  </div>
                  <div className="bg-blue-50 p-4 rounded-lg text-sm text-blue-700 max-w-sm mx-auto flex items-start gap-3 text-left">
                    <ShieldCheck className="w-5 h-5 shrink-0" />
                    <p>Your payment is protected by Printeasy Escrow. Money is only released after you confirm the print quality.</p>
                  </div>
                  <Button onClick={() => setLocation("/orders")} className="w-full max-w-sm">
                    Go to My Orders
                  </Button>
                </motion.div>
              )}
            </AnimatePresence>
          </div>
        </div>

        {/* Sidebar / Info */}
        <div className="hidden lg:block space-y-6">
          <Card className="bg-slate-50 border-slate-200">
            <CardHeader>
              <CardTitle className="flex items-center gap-2 text-lg">
                <ShieldCheck className="w-5 h-5 text-primary" />
                Printeasy Guarantee
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-4 text-sm text-muted-foreground">
              <p>1. <strong>Secure Escrow:</strong> Payments are held securely until you approve the job.</p>
              <p>2. <strong>Privacy First:</strong> Files are sandboxed and automatically deleted after printing.</p>
              <p>3. <strong>Quality Promise:</strong> Dispute resolution available if prints don't match your request.</p>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
               <CardTitle className="text-lg">Shop Services</CardTitle>
            </CardHeader>
            <CardContent className="space-y-2">
              {Object.entries(shop.services).map(([service, price]) => (
                <div key={service} className="flex justify-between text-sm">
                  <span className="capitalize">{service.replace('_', ' ')}</span>
                  <span className="font-mono text-muted-foreground">K{price}</span>
                </div>
              ))}
            </CardContent>
          </Card>
        </div>
      </div>
    </div>
  );
}
