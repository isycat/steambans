interface BadgeProps {
    variant: 'vac' | 'game' | 'no-ban' | 'smurf' | 'smurf-recent';
    children: React.ReactNode;
    title?: string;
}

function Badge({variant, children, title}: BadgeProps) {
    const className = variant === 'vac' ? 'badge-vac' : 
                      variant === 'game' ? 'badge-game' : 
                      variant === 'smurf-recent' ? 'badge-smurf-recent' : 
                      variant === 'smurf' ? 'badge-smurf' : 
                      'badge-no-ban';
    return (
        <span className={className} title={title}>
            {children}
        </span>
    );
}

export default Badge;
