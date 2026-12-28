import { useState, useEffect } from "react";
import { Card, CardContent, CardHeader, CardTitle, CardDescription } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { useToast } from "@/hooks/use-toast";
import { Settings, DollarSign, Truck, Clock, Save } from "lucide-react";

export default function BusinessSettings() {
  const { toast } = useToast();
  const [saving, setSaving] = useState(false);

  // Pricing Settings
  const [priceBW, setPriceBW] = useState("1.50");
  const [priceColor, setPriceColor] = useState("5.00");
  
  // Services Pricing
  const [serviceBinding, setServiceBinding] = useState("15");
  const [serviceStaple, setServiceStaple] = useState("2");
  const [serviceLamination, setServiceLamination] = useState("10");
  const [serviceHolePunch, setServiceHolePunch] = useState("1");

  // Delivery Settings
  const [deliveryBaseRate, setDeliveryBaseRate] = useState("20");

  // Rush Multipliers
  const [rushStandard, setRushStandard] = useState("1.0");
  const [rushExpress, setRushExpress] = useState("1.5");
  const [rushUrgent, setRushUrgent] = useState("2.0");

  // Shop Info
  const [shopName, setShopName] = useState("FastPrint Campus");
  const [shopLocation, setShopLocation] = useState("Student Union Building");
  const [shopStatus, setShopStatus] = useState("active");

  const handleSave = async () => {
    setSaving(true);
    
    try {
      // In production, this would call the API
      const shopData = {
        name: shopName,
        location: shopLocation,
        status: shopStatus,
        priceBW,
        priceColor,
        services: {
          binding: parseFloat(serviceBinding),
          staple: parseFloat(serviceStaple),
          lamination: parseFloat(serviceLamination),
          hole_punch: parseFloat(serviceHolePunch),
        },
        rushMultipliers: {
          standard: parseFloat(rushStandard),
          express: parseFloat(rushExpress),
          urgent: parseFloat(rushUrgent),
        },
        deliveryBaseRate,
      };

      // Mock API call
      await new Promise(resolve => setTimeout(resolve, 1000));

      toast({
        title: "Settings Saved",
        description: "Your shop settings have been updated successfully.",
      });
    } catch (error) {
      toast({
        title: "Error",
        description: "Failed to save settings. Please try again.",
        variant: "destructive",
      });
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-3xl font-display font-bold">Settings</h1>
          <p className="text-muted-foreground">Manage your shop configuration and pricing</p>
        </div>
        <Button
          onClick={handleSave}
          disabled={saving}
          data-testid="button-save-settings"
        >
          {saving ? (
            <>
              <span className="animate-spin mr-2">⏳</span>
              Saving...
            </>
          ) : (
            <>
              <Save className="w-4 h-4 mr-2" />
              Save All Changes
            </>
          )}
        </Button>
      </div>

      <Tabs defaultValue="general" className="space-y-6">
        <TabsList data-testid="tabs-settings">
          <TabsTrigger value="general" data-testid="tab-general">
            <Settings className="w-4 h-4 mr-2" />
            General
          </TabsTrigger>
          <TabsTrigger value="pricing" data-testid="tab-pricing">
            <DollarSign className="w-4 h-4 mr-2" />
            Pricing
          </TabsTrigger>
          <TabsTrigger value="delivery" data-testid="tab-delivery">
            <Truck className="w-4 h-4 mr-2" />
            Delivery
          </TabsTrigger>
          <TabsTrigger value="rush" data-testid="tab-rush">
            <Clock className="w-4 h-4 mr-2" />
            Rush Orders
          </TabsTrigger>
        </TabsList>

        <TabsContent value="general" className="space-y-4">
          <Card>
            <CardHeader>
              <CardTitle>Shop Information</CardTitle>
              <CardDescription>Basic details about your print shop</CardDescription>
            </CardHeader>
            <CardContent className="space-y-4">
              <div className="space-y-2">
                <Label htmlFor="shopName">Shop Name</Label>
                <Input
                  id="shopName"
                  value={shopName}
                  onChange={(e) => setShopName(e.target.value)}
                  data-testid="input-shop-name"
                />
              </div>

              <div className="space-y-2">
                <Label htmlFor="shopLocation">Location</Label>
                <Input
                  id="shopLocation"
                  value={shopLocation}
                  onChange={(e) => setShopLocation(e.target.value)}
                  data-testid="input-shop-location"
                />
              </div>

              <div className="space-y-2">
                <Label htmlFor="shopStatus">Shop Status</Label>
                <select
                  id="shopStatus"
                  value={shopStatus}
                  onChange={(e) => setShopStatus(e.target.value)}
                  className="w-full px-3 py-2 border rounded-md"
                  data-testid="select-shop-status"
                >
                  <option value="active">Active</option>
                  <option value="busy">Busy</option>
                  <option value="closed">Closed</option>
                </select>
              </div>
            </CardContent>
          </Card>
        </TabsContent>

        <TabsContent value="pricing" className="space-y-4">
          <Card>
            <CardHeader>
              <CardTitle>Base Printing Prices</CardTitle>
              <CardDescription>Price per page for printing services</CardDescription>
            </CardHeader>
            <CardContent className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <div className="space-y-2">
                <Label htmlFor="priceBW">Black & White (per page)</Label>
                <div className="relative">
                  <span className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground">K</span>
                  <Input
                    id="priceBW"
                    type="number"
                    step="0.10"
                    value={priceBW}
                    onChange={(e) => setPriceBW(e.target.value)}
                    className="pl-8"
                    data-testid="input-price-bw"
                  />
                </div>
              </div>

              <div className="space-y-2">
                <Label htmlFor="priceColor">Color (per page)</Label>
                <div className="relative">
                  <span className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground">K</span>
                  <Input
                    id="priceColor"
                    type="number"
                    step="0.10"
                    value={priceColor}
                    onChange={(e) => setPriceColor(e.target.value)}
                    className="pl-8"
                    data-testid="input-price-color"
                  />
                </div>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Finishing Services</CardTitle>
              <CardDescription>Prices for additional services</CardDescription>
            </CardHeader>
            <CardContent className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <div className="space-y-2">
                <Label htmlFor="serviceBinding">Binding (per document)</Label>
                <div className="relative">
                  <span className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground">K</span>
                  <Input
                    id="serviceBinding"
                    type="number"
                    step="1"
                    value={serviceBinding}
                    onChange={(e) => setServiceBinding(e.target.value)}
                    className="pl-8"
                    data-testid="input-service-binding"
                  />
                </div>
              </div>

              <div className="space-y-2">
                <Label htmlFor="serviceStaple">Stapling (per document)</Label>
                <div className="relative">
                  <span className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground">K</span>
                  <Input
                    id="serviceStaple"
                    type="number"
                    step="0.50"
                    value={serviceStaple}
                    onChange={(e) => setServiceStaple(e.target.value)}
                    className="pl-8"
                    data-testid="input-service-staple"
                  />
                </div>
              </div>

              <div className="space-y-2">
                <Label htmlFor="serviceLamination">Lamination (per document)</Label>
                <div className="relative">
                  <span className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground">K</span>
                  <Input
                    id="serviceLamination"
                    type="number"
                    step="1"
                    value={serviceLamination}
                    onChange={(e) => setServiceLamination(e.target.value)}
                    className="pl-8"
                    data-testid="input-service-lamination"
                  />
                </div>
              </div>

              <div className="space-y-2">
                <Label htmlFor="serviceHolePunch">Hole Punch (per document)</Label>
                <div className="relative">
                  <span className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground">K</span>
                  <Input
                    id="serviceHolePunch"
                    type="number"
                    step="0.50"
                    value={serviceHolePunch}
                    onChange={(e) => setServiceHolePunch(e.target.value)}
                    className="pl-8"
                    data-testid="input-service-hole-punch"
                  />
                </div>
              </div>
            </CardContent>
          </Card>
        </TabsContent>

        <TabsContent value="delivery" className="space-y-4">
          <Card>
            <CardHeader>
              <CardTitle>Delivery Pricing</CardTitle>
              <CardDescription>Configure delivery cost calculation</CardDescription>
            </CardHeader>
            <CardContent className="space-y-4">
              <div className="space-y-2">
                <Label htmlFor="deliveryBaseRate">Base Rate (per km)</Label>
                <div className="relative">
                  <span className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground">K</span>
                  <Input
                    id="deliveryBaseRate"
                    type="number"
                    step="1"
                    value={deliveryBaseRate}
                    onChange={(e) => setDeliveryBaseRate(e.target.value)}
                    className="pl-8"
                    data-testid="input-delivery-base-rate"
                  />
                </div>
                <p className="text-sm text-muted-foreground">
                  Base delivery cost uses exponential falloff based on order quantity
                </p>
              </div>
            </CardContent>
          </Card>
        </TabsContent>

        <TabsContent value="rush" className="space-y-4">
          <Card>
            <CardHeader>
              <CardTitle>Rush Order Multipliers</CardTitle>
              <CardDescription>Price multipliers for different urgency levels</CardDescription>
            </CardHeader>
            <CardContent className="grid grid-cols-1 md:grid-cols-3 gap-4">
              <div className="space-y-2">
                <Label htmlFor="rushStandard">Standard (1-2 days)</Label>
                <Input
                  id="rushStandard"
                  type="number"
                  step="0.1"
                  value={rushStandard}
                  onChange={(e) => setRushStandard(e.target.value)}
                  data-testid="input-rush-standard"
                />
                <p className="text-sm text-muted-foreground">No extra charge</p>
              </div>

              <div className="space-y-2">
                <Label htmlFor="rushExpress">Express (Same day)</Label>
                <Input
                  id="rushExpress"
                  type="number"
                  step="0.1"
                  value={rushExpress}
                  onChange={(e) => setRushExpress(e.target.value)}
                  data-testid="input-rush-express"
                />
                <p className="text-sm text-muted-foreground">+50% default</p>
              </div>

              <div className="space-y-2">
                <Label htmlFor="rushUrgent">Urgent (2-4 hours)</Label>
                <Input
                  id="rushUrgent"
                  type="number"
                  step="0.1"
                  value={rushUrgent}
                  onChange={(e) => setRushUrgent(e.target.value)}
                  data-testid="input-rush-urgent"
                />
                <p className="text-sm text-muted-foreground">+100% default</p>
              </div>
            </CardContent>
          </Card>
        </TabsContent>
      </Tabs>
    </div>
  );
}
