import { Link, useLocation } from "wouter";
import { Printer, User, ShoppingBag, Menu, X, Store } from "lucide-react";
import { useState } from "react";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { Sheet, SheetContent, SheetTrigger } from "@/components/ui/sheet";

export function Layout({ children }: { children: React.ReactNode }) {
  const [location, setLocation] = useLocation();
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false);
  const [isBusinessMode, setIsBusinessMode] = useState(location.startsWith("/business"));

  const customerNavItems = [
    { href: "/", label: "Find Shops", icon: Printer },
    { href: "/orders", label: "My Orders", icon: ShoppingBag },
    { href: "/in-shop", label: "Print In-Shop", icon: Printer },
  ];

  const businessNavItems = [
    { href: "/business", label: "Dashboard", icon: Store },
    { href: "/business/orders", label: "Orders", icon: ShoppingBag },
    { href: "/business/settings", label: "Settings", icon: Menu },
  ];

  const navItems = isBusinessMode ? businessNavItems : customerNavItems;

  const toggleMode = () => {
    if (isBusinessMode) {
      setIsBusinessMode(false);
      setLocation("/");
    } else {
      setIsBusinessMode(true);
      setLocation("/business");
    }
  };

  return (
    <div className="min-h-screen bg-background font-sans text-foreground flex flex-col">
      <header className="sticky top-0 z-50 w-full border-b bg-white/80 backdrop-blur-md supports-[backdrop-filter]:bg-white/60">
        <div className="container mx-auto px-4 h-16 flex items-center justify-between">
          <Link href={isBusinessMode ? "/business" : "/"}>
            <a className="flex items-center gap-2 font-display font-bold text-2xl text-primary hover:opacity-90 transition-opacity">
              <div className="w-8 h-8 rounded-lg bg-primary flex items-center justify-center text-primary-foreground">
                <Printer className="w-5 h-5" />
              </div>
              Printeasy <span className="text-xs font-normal text-muted-foreground self-end mb-1 ml-1">{isBusinessMode ? "Business" : ""}</span>
            </a>
          </Link>

          {/* Desktop Nav */}
          <nav className="hidden md:flex items-center gap-6">
            {navItems.map((item) => (
              <Link key={item.href} href={item.href}>
                <a
                  className={cn(
                    "text-sm font-medium transition-colors hover:text-primary flex items-center gap-2",
                    location === item.href || (item.href !== "/" && location.startsWith(item.href))
                      ? "text-primary font-semibold"
                      : "text-muted-foreground"
                  )}
                >
                  {item.label}
                </a>
              </Link>
            ))}
            
            <div className="h-6 w-px bg-border mx-2"></div>

            <Button variant="outline" size="sm" onClick={toggleMode} className="text-xs">
              {isBusinessMode ? "Switch to Customer" : "Business Login"}
            </Button>
          </nav>

          {/* Mobile Nav */}
          <Sheet open={isMobileMenuOpen} onOpenChange={setIsMobileMenuOpen}>
            <SheetTrigger asChild className="md:hidden">
              <Button variant="ghost" size="icon">
                <Menu className="w-5 h-5" />
              </Button>
            </SheetTrigger>
            <SheetContent side="right" className="w-[300px] sm:w-[400px]">
              <nav className="flex flex-col gap-4 mt-8">
                {navItems.map((item) => (
                  <Link key={item.href} href={item.href}>
                    <a
                      onClick={() => setIsMobileMenuOpen(false)}
                      className={cn(
                        "text-lg font-medium transition-colors hover:text-primary flex items-center gap-3 p-2 rounded-md hover:bg-accent",
                        location === item.href
                          ? "text-primary bg-accent/50"
                          : "text-muted-foreground"
                      )}
                    >
                      <item.icon className="w-5 h-5" />
                      {item.label}
                    </a>
                  </Link>
                ))}
                <div className="h-px bg-border my-2"></div>
                <Button variant="outline" onClick={() => { toggleMode(); setIsMobileMenuOpen(false); }}>
                  {isBusinessMode ? "Switch to Customer" : "Business Login"}
                </Button>
              </nav>
            </SheetContent>
          </Sheet>
        </div>
      </header>

      <main className="flex-1 container mx-auto px-4 py-6 md:py-8">
        {children}
      </main>

      <footer className="border-t bg-white py-8 mt-auto">
        <div className="container mx-auto px-4 text-center text-sm text-muted-foreground">
          <p>&copy; 2025 Printeasy. All rights reserved.</p>
        </div>
      </footer>
    </div>
  );
}
