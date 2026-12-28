import { Switch, Route } from "wouter";
import { queryClient } from "./lib/queryClient";
import { QueryClientProvider } from "@tanstack/react-query";
import { Toaster } from "@/components/ui/toaster";
import { TooltipProvider } from "@/components/ui/tooltip";
import NotFound from "@/pages/not-found";
import { Layout } from "@/components/layout";
import Home from "@/pages/home";
import ShopDetails from "@/pages/shop-details";
import Orders from "@/pages/orders";
import InShop from "@/pages/in-shop";
import BusinessDashboard from "@/pages/business-dashboard";
import BusinessOrderDetails from "@/pages/business-order-details";
import BusinessSettings from "@/pages/business-settings";

function Router() {
  return (
    <Layout>
      <Switch>
        {/* Customer Routes */}
        <Route path="/" component={Home} />
        <Route path="/shop/:id" component={ShopDetails} />
        <Route path="/orders" component={Orders} />
        <Route path="/in-shop" component={InShop} />
        
        {/* Business Routes */}
        <Route path="/business" component={BusinessDashboard} />
        <Route path="/business/orders" component={BusinessDashboard} />
        <Route path="/business/orders/:id" component={BusinessOrderDetails} />
        <Route path="/business/settings" component={BusinessSettings} />

        <Route component={NotFound} />
      </Switch>
    </Layout>
  );
}

function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <TooltipProvider>
        <Toaster />
        <Router />
      </TooltipProvider>
    </QueryClientProvider>
  );
}

export default App;
