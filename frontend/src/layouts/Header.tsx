import React, { useState, useRef, useEffect } from 'react';
import { NavLink, Link, useNavigate } from 'react-router-dom';
import { MapPin, ChevronDown, ShoppingBag, ShoppingCart, Menu, X, User, Check, LogOut } from 'lucide-react';
import { ThemeToggle } from '../components/ThemeToggle';
import { ConfirmDialog } from '../components/common';
import { cartService } from '../services/cartService';
import { batchService } from '../services/batchService';
import { orderService } from '../services/orderService';
import { useAuth } from '../features/auth/useAuth';

export const Header: React.FC = () => {
  const navigate = useNavigate();
  const { user, isAuthenticated, logout } = useAuth();

  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [logoutConfirmOpen, setLogoutConfirmOpen] = useState(false);
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [clusterDropdownOpen, setClusterDropdownOpen] = useState(false);
  const [selectedCluster, setSelectedCluster] = useState('Madhapur, Hyderabad – 500081');
  const [cartTotalItems, setCartTotalItems] = useState<number>(0);
  const [activeOrdersCount, setActiveOrdersCount] = useState<number>(0);
  const clusterDropdownRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!isAuthenticated) return;

    cartService.getCart()
      .then((cart) => setCartTotalItems(cart.totalItems))
      .catch(() => {});

    const refreshOrdersCount = () => {
      Promise.all([
        batchService.getMyPledges().catch(() => []),
        orderService.getUserOrders().catch(() => []),
      ]).then(([pledges, orders]) => {
        const activePledges = pledges.filter(
          (p) => p.status === 'ACTIVE' || p.status === 'PAYMENT_PENDING'
        ).length;
        const activeOrders = orders.filter(
          (o) => o.status !== 'CANCELLED' && o.status !== 'DELIVERED'
        ).length;
        setActiveOrdersCount(activePledges + activeOrders);
      });
    };

    refreshOrdersCount();

    const cleanupCart = cartService.onCartUpdated((cart) => {
      setCartTotalItems(cart.totalItems);
    });
    const cleanupOrders = orderService.onOrdersUpdated(refreshOrdersCount);
    return () => {
      cleanupCart();
      cleanupOrders();
    };
  }, [isAuthenticated]);

  const displayCartItems = isAuthenticated ? cartTotalItems : 0;
  const displayOrdersCount = isAuthenticated ? activeOrdersCount : 0;

  const availableClusters = [
    { name: 'Madhapur, Hyderabad – 500081', activePools: 6, families: 284 },
    { name: 'Gachibowli, Hyderabad – 500032', activePools: 5, families: 215 },
    { name: 'Jubilee Hills, Hyderabad – 500033', activePools: 4, families: 190 },
    { name: 'Kondapur, Hyderabad – 500084', activePools: 5, families: 175 },
    { name: 'Banjara Hills, Hyderabad – 500034', activePools: 3, families: 140 },
    { name: 'Kukatpally, Hyderabad – 500072', activePools: 4, families: 160 },
  ];

  useEffect(() => {
    const handleClickOutside = (event: MouseEvent) => {
      if (
        clusterDropdownRef.current &&
        !clusterDropdownRef.current.contains(event.target as Node)
      ) {
        setClusterDropdownOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClickOutside);
    return () => document.removeEventListener('mousedown', handleClickOutside);
  }, []);

  const handleConfirmLogout = async () => {
    setIsLoggingOut(true);
    try {
      await logout();
      setLogoutConfirmOpen(false);
      navigate('/', { replace: true });
    } finally {
      setIsLoggingOut(false);
    }
  };

  const displayName = user?.fullName || 'Account';

  return (
    <header className="sticky top-0 z-40 bg-white/95 dark:bg-slate-900/95 backdrop-blur-md border-b border-slate-200 dark:border-slate-800 transition-colors">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex items-center justify-between h-16 gap-4">
          {/* Logo & Cluster Selector */}
          <div className="flex items-center gap-4 sm:gap-6">
            <Link to="/" className="flex items-center gap-2 group flex-shrink-0">
              <div className="w-9 h-9 rounded-xl bg-emerald-700 dark:bg-emerald-600 flex items-center justify-center text-white shadow-xs group-hover:scale-105 transition">
                <ShoppingBag className="w-5 h-5" />
              </div>
              <div className="flex flex-col">
                <span className="text-xl font-black tracking-tight text-slate-900 dark:text-white leading-none">
                  Neighbour<span className="text-emerald-700 dark:text-emerald-500">Buy</span>
                </span>
                <span className="text-[10px] font-semibold text-slate-400 dark:text-slate-500 tracking-wider uppercase mt-0.5">
                  GatherCart Platform
                </span>
              </div>
            </Link>

            {/* Location Selector Dropdown */}
            <div className="relative hidden lg:block" ref={clusterDropdownRef}>
              <button
                type="button"
                onClick={() => setClusterDropdownOpen(!clusterDropdownOpen)}
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-full bg-slate-100/80 dark:bg-slate-800/80 border border-slate-200/80 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-200/60 dark:hover:bg-slate-700 transition cursor-pointer"
                aria-expanded={clusterDropdownOpen}
              >
                <MapPin className="w-3.5 h-3.5 text-emerald-700 dark:text-emerald-500" />
                <span>{selectedCluster}</span>
                <ChevronDown className="w-3.5 h-3.5 text-slate-400" />
              </button>

              {clusterDropdownOpen && (
                <div className="absolute left-0 mt-2 w-72 rounded-2xl bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 shadow-xl py-2 z-50 animate-in fade-in zoom-in-95 duration-150">
                  <div className="px-3 py-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400 dark:text-slate-500 border-b border-slate-100 dark:border-slate-700/60 mb-1">
                    Select Your Buying Cluster
                  </div>
                  {availableClusters.map((cluster) => (
                    <button
                      key={cluster.name}
                      type="button"
                      onClick={() => {
                        setSelectedCluster(cluster.name);
                        setClusterDropdownOpen(false);
                      }}
                      className="w-full flex items-start justify-between px-3.5 py-2 text-left text-xs hover:bg-slate-50 dark:hover:bg-slate-700/60 transition"
                    >
                      <div>
                        <div
                          className={`font-semibold ${
                            selectedCluster === cluster.name
                              ? 'text-emerald-700 dark:text-emerald-400'
                              : 'text-slate-800 dark:text-slate-200'
                          }`}
                        >
                          {cluster.name.split('–')[0]}
                        </div>
                        <div className="text-[11px] text-slate-400 dark:text-slate-500">
                          {cluster.families} families • {cluster.activePools} active pools
                        </div>
                      </div>
                      {selectedCluster === cluster.name && (
                        <Check className="w-4 h-4 text-emerald-600 dark:text-emerald-400 flex-shrink-0 mt-0.5" />
                      )}
                    </button>
                  ))}
                </div>
              )}
            </div>
          </div>

          {/* Desktop Navigation Links */}
          <nav className="hidden md:flex items-center gap-1">
            <NavLink
              to="/"
              end
              className={({ isActive }) =>
                `px-3.5 py-2 rounded-xl text-xs font-semibold transition ${
                  isActive
                    ? 'bg-emerald-700 text-white shadow-xs dark:bg-emerald-600'
                    : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`
              }
            >
              Active Offers
            </NavLink>

            <NavLink
              to="/how-it-works"
              className={({ isActive }) =>
                `px-3.5 py-2 rounded-xl text-xs font-semibold transition ${
                  isActive
                    ? 'bg-emerald-700 text-white shadow-xs dark:bg-emerald-600'
                    : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`
              }
            >
              How It Works
            </NavLink>

            <NavLink
              to="/cart"
              className={({ isActive }) =>
                `flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold transition ${
                  isActive
                    ? 'bg-emerald-700 text-white shadow-xs dark:bg-emerald-600'
                    : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`
              }
            >
              <ShoppingCart className="w-3.5 h-3.5" />
              <span>Cart</span>
              {displayCartItems > 0 && (
                <span className="min-w-4 h-4 px-1 rounded-full bg-emerald-100 dark:bg-emerald-950 text-emerald-800 dark:text-emerald-300 text-[10px] font-bold flex items-center justify-center">
                  {displayCartItems}
                </span>
              )}
            </NavLink>

            <NavLink
              to="/orders"
              className={({ isActive }) =>
                `flex items-center gap-1.5 px-3.5 py-2 rounded-xl text-xs font-semibold transition ${
                  isActive
                    ? 'bg-emerald-700 text-white shadow-xs dark:bg-emerald-600'
                    : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`
              }
            >
              <span>My Orders</span>
              {displayOrdersCount > 0 && (
                <span className="min-w-4 h-4 px-1 rounded-full bg-emerald-100 dark:bg-emerald-950 text-emerald-800 dark:text-emerald-300 text-[10px] font-bold flex items-center justify-center">
                  {displayOrdersCount}
                </span>
              )}
            </NavLink>
          </nav>

          {/* Right Controls: Theme Toggle & User Auth */}
          <div className="flex items-center gap-2 sm:gap-3">
            <ThemeToggle />

            {isAuthenticated ? (
              <div className="hidden sm:flex items-center gap-2">
                <Link
                  to="/profile"
                  className="flex items-center gap-2 p-1.5 pr-3 rounded-full bg-slate-50 dark:bg-slate-800/50 border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-700 transition"
                >
                  <div className="w-7 h-7 rounded-full bg-gradient-to-tr from-emerald-600 to-teal-500 text-white flex items-center justify-center text-xs font-bold overflow-hidden shadow-xs">
                    {displayName.charAt(0).toUpperCase()}
                  </div>
                  <span className="text-xs font-semibold text-slate-800 dark:text-slate-200 max-w-[120px] truncate">
                    {displayName}
                  </span>
                </Link>
                <button
                  type="button"
                  onClick={() => setLogoutConfirmOpen(true)}
                  title="Sign out"
                  aria-label="Sign out"
                  className="p-2 rounded-xl text-slate-500 hover:text-rose-600 dark:text-slate-400 dark:hover:text-rose-400 hover:bg-slate-100 dark:hover:bg-slate-800 transition cursor-pointer"
                >
                  <LogOut className="w-4 h-4" />
                </button>
              </div>
            ) : (
              <div className="hidden sm:flex items-center gap-2">
                <Link
                  to="/login"
                  className="px-3 py-1.5 rounded-xl text-xs font-semibold text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 transition"
                >
                  Log In
                </Link>
                <Link
                  to="/register"
                  className="px-3.5 py-1.5 rounded-xl text-xs font-semibold bg-emerald-700 hover:bg-emerald-800 text-white shadow-xs transition"
                >
                  Join Cluster
                </Link>
              </div>
            )}

            {/* Mobile menu button */}
            <button
              type="button"
              onClick={() => setMobileMenuOpen(!mobileMenuOpen)}
              className="md:hidden p-2 rounded-xl text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 focus:outline-none"
              aria-label="Toggle navigation menu"
            >
              {mobileMenuOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
            </button>
          </div>
        </div>

        {/* Mobile menu dropdown */}
        {mobileMenuOpen && (
          <div className="md:hidden py-4 border-t border-slate-200 dark:border-slate-800 space-y-2 animate-in slide-in-from-top-2 duration-150">
            <div className="flex items-center justify-between px-3 py-2 text-xs font-medium text-slate-600 dark:text-slate-400 bg-slate-50 dark:bg-slate-800/50 rounded-xl mb-2">
              <div className="flex items-center gap-1.5">
                <MapPin className="w-3.5 h-3.5 text-emerald-600" />
                <span>{selectedCluster}</span>
              </div>
            </div>

            <NavLink
              to="/"
              end
              onClick={() => setMobileMenuOpen(false)}
              className={({ isActive }) =>
                `block px-3.5 py-2.5 rounded-xl text-sm font-semibold ${
                  isActive
                    ? 'bg-emerald-700 text-white dark:bg-emerald-600'
                    : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`
              }
            >
              Active Offers
            </NavLink>

            <NavLink
              to="/how-it-works"
              onClick={() => setMobileMenuOpen(false)}
              className={({ isActive }) =>
                `block px-3.5 py-2.5 rounded-xl text-sm font-semibold ${
                  isActive
                    ? 'bg-emerald-700 text-white dark:bg-emerald-600'
                    : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`
              }
            >
              How It Works
            </NavLink>

            <NavLink
              to="/cart"
              onClick={() => setMobileMenuOpen(false)}
              className={({ isActive }) =>
                `flex items-center justify-between px-3.5 py-2.5 rounded-xl text-sm font-semibold ${
                  isActive
                    ? 'bg-emerald-700 text-white dark:bg-emerald-600'
                    : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`
              }
            >
              <div className="flex items-center gap-2">
                <ShoppingCart className="w-4 h-4 text-emerald-600 dark:text-emerald-400" />
                <span>Cart</span>
              </div>
              {displayCartItems > 0 && (
                <span className="min-w-5 h-5 px-1.5 rounded-full bg-emerald-100 dark:bg-emerald-950 text-emerald-800 dark:text-emerald-300 text-xs font-bold flex items-center justify-center">
                  {displayCartItems}
                </span>
              )}
            </NavLink>

            <NavLink
              to="/orders"
              onClick={() => setMobileMenuOpen(false)}
              className={({ isActive }) =>
                `flex items-center justify-between px-3.5 py-2.5 rounded-xl text-sm font-semibold ${
                  isActive
                    ? 'bg-emerald-700 text-white dark:bg-emerald-600'
                    : 'text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`
              }
            >
              <span>My Orders</span>
              {displayOrdersCount > 0 && (
                <span className="min-w-5 h-5 px-1.5 rounded-full bg-emerald-100 dark:bg-emerald-950 text-emerald-800 dark:text-emerald-300 text-xs font-bold flex items-center justify-center">
                  {displayOrdersCount}
                </span>
              )}
            </NavLink>

            {isAuthenticated ? (
              <div className="pt-2 border-t border-slate-100 dark:border-slate-800 space-y-1">
                <Link
                  to="/profile"
                  onClick={() => setMobileMenuOpen(false)}
                  className="flex items-center gap-2 px-3.5 py-2.5 rounded-xl text-sm font-semibold text-slate-700 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 transition"
                >
                  <User className="w-4 h-4 text-emerald-600" />
                  <span>{displayName}</span>
                </Link>
                <button
                  type="button"
                  onClick={() => {
                    setMobileMenuOpen(false);
                    setLogoutConfirmOpen(true);
                  }}
                  className="w-full flex items-center gap-2 px-3.5 py-2 text-sm font-semibold text-rose-600 dark:text-rose-400 hover:bg-rose-50 dark:hover:bg-rose-950/30 rounded-xl transition"
                >
                  <LogOut className="w-4 h-4" />
                  <span>Log Out</span>
                </button>
              </div>
            ) : (
              <div className="pt-2 border-t border-slate-100 dark:border-slate-800 grid grid-cols-2 gap-2 px-2">
                <Link
                  to="/login"
                  onClick={() => setMobileMenuOpen(false)}
                  className="text-center py-2 text-sm font-semibold text-slate-700 dark:text-slate-300 bg-slate-100 dark:bg-slate-800 rounded-xl"
                >
                  Log In
                </Link>
                <Link
                  to="/register"
                  onClick={() => setMobileMenuOpen(false)}
                  className="text-center py-2 text-sm font-semibold text-white bg-emerald-700 rounded-xl shadow-xs"
                >
                  Join
                </Link>
              </div>
            )}
          </div>
        )}
      </div>

      <ConfirmDialog
        isOpen={logoutConfirmOpen}
        onClose={() => { if (!isLoggingOut) setLogoutConfirmOpen(false); }}
        onConfirm={handleConfirmLogout}
        title="Sign out of NeighbourBuy?"
        message={
          <span>
            You are signed in as <strong>{displayName}</strong>
            {user?.email ? ` (${user.email})` : ''}. Are you sure you want to log out?
          </span>
        }
        confirmLabel="Sign Out"
        cancelLabel="Stay Signed In"
        variant="danger"
        isLoading={isLoggingOut}
      />
    </header>
  );
};
