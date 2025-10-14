import {useEffect, useRef, useState} from 'react';
import * as d3Force from 'd3-force';
import * as d3Selection from 'd3-selection';
import * as d3Zoom from 'd3-zoom';
import * as d3Drag from 'd3-drag';
import type {FriendData, ProfileSummary, SteamID64} from '../types/steam';

interface NetworkNode extends d3Force.SimulationNodeDatum {
    id: SteamID64;
    name: string;
    vacBanned: boolean;
    gameBans: number;
    friendBanCount: number;
    isCenter: boolean;
}

interface NetworkLink extends d3Force.SimulationLinkDatum<NetworkNode> {
    source: NetworkNode | SteamID64;
    target: NetworkNode | SteamID64;
}

interface NetworkGraphProps {
    mainProfile: ProfileSummary;
    friends: FriendData[];
    friendsOfFriends: Map<SteamID64, FriendData[]>;
    onClose: () => void;
}

function NetworkGraph({mainProfile, friends, friendsOfFriends, onClose}: NetworkGraphProps) {
    const svgRef = useRef<SVGSVGElement>(null);
    const tooltipRef = useRef<HTMLDivElement>(null);
    const [dimensions, setDimensions] = useState({width: 800, height: 600});
    const [tooltip, setTooltip] = useState<{visible: boolean; x: number; y: number; content: string}>({
        visible: false,
        x: 0,
        y: 0,
        content: '',
    });

    useEffect(() => {
        const updateDimensions = () => {
            const width = window.innerWidth;
            const height = window.innerHeight;
            setDimensions({width, height});
        };

        updateDimensions();
        window.addEventListener('resize', updateDimensions);
        return () => window.removeEventListener('resize', updateDimensions);
    }, []);

    useEffect(() => {
        if (!svgRef.current) return;

        const {width, height} = dimensions;
        const svg = d3Selection.select(svgRef.current);
        svg.selectAll('*').remove();

        // Create nodes and links
        const nodes: NetworkNode[] = [];
        const links: NetworkLink[] = [];
        const nodeMap = new Map<SteamID64, NetworkNode>();

        // Calculate friend ban counts
        const calculateFriendBanCount = (steamId: SteamID64): number => {
            const friendsList = friendsOfFriends.get(steamId) || [];
            return friendsList.filter(f => f.bans.VACBanned || f.bans.NumberOfGameBans > 0).length;
        };

        // Add center node (main profile)
        const centerNode: NetworkNode = {
            id: mainProfile.id64,
            name: mainProfile.persona,
            vacBanned: mainProfile.vacBanned,
            gameBans: mainProfile.gameBans,
            friendBanCount: friends.filter(f => f.bans.VACBanned || f.bans.NumberOfGameBans > 0).length,
            isCenter: true,
            x: width / 2,
            y: height / 2,
            fx: width / 2,
            fy: height / 2,
        };
        nodes.push(centerNode);
        nodeMap.set(mainProfile.id64, centerNode);

        // Add first-level friends (depth 1)
        friends.forEach(friend => {
            const node: NetworkNode = {
                id: friend.player.steamid,
                name: friend.player.personaname,
                vacBanned: friend.bans.VACBanned,
                gameBans: friend.bans.NumberOfGameBans,
                friendBanCount: calculateFriendBanCount(friend.player.steamid),
                isCenter: false,
            };
            nodes.push(node);
            nodeMap.set(friend.player.steamid, node);

            // Link to center
            links.push({
                source: centerNode,
                target: node,
            });
        });

        // Add second-level friends (friends of friends, depth 2)
        const addedFoF = new Set<SteamID64>();
        friendsOfFriends.forEach((fofList, parentId) => {
            fofList.forEach(fof => {
                if (!nodeMap.has(fof.player.steamid) && !addedFoF.has(fof.player.steamid)) {
                    const node: NetworkNode = {
                        id: fof.player.steamid,
                        name: fof.player.personaname,
                        vacBanned: fof.bans.VACBanned,
                        gameBans: fof.bans.NumberOfGameBans,
                        friendBanCount: 0, // Don't have data for depth 3
                        isCenter: false,
                    };
                    nodes.push(node);
                    nodeMap.set(fof.player.steamid, node);
                    addedFoF.add(fof.player.steamid);
                }

                // Link to parent friend
                const parentNode = nodeMap.get(parentId);
                const targetNode = nodeMap.get(fof.player.steamid);
                if (parentNode && targetNode) {
                    links.push({
                        source: parentNode,
                        target: targetNode,
                    });
                }
            });
        });

        // Create zoom behavior
        const g = svg.append('g');
        const zoom = d3Zoom.zoom<SVGSVGElement, unknown>()
            .scaleExtent([0.1, 4])
            .on('zoom', (event) => {
                g.attr('transform', event.transform);
            });
        svg.call(zoom);

        // Create links
        const link = g.append('g')
            .selectAll('line')
            .data(links)
            .join('line')
            .attr('stroke', '#999')
            .attr('stroke-opacity', 0.3)
            .attr('stroke-width', 1);

        // Create nodes
        const node = g.append('g')
            .selectAll('circle')
            .data(nodes)
            .join('circle')
            .attr('r', d => {
                if (d.isCenter) return 12;
                // Size based on friend ban count (4-10px)
                return Math.max(4, Math.min(10, 4 + d.friendBanCount / 3));
            })
            .attr('fill', d => {
                if (d.vacBanned) return 'rgba(244, 63, 94, 0.8)'; // rose-500 with opacity
                if (d.gameBans > 0) return 'rgba(245, 158, 11, 0.8)'; // amber-500 with opacity
                return 'rgba(16, 185, 129, 0.8)'; // emerald-500 with opacity
            })
            .attr('stroke', d => {
                if (d.vacBanned) return '#fda4af'; // rose-300
                if (d.gameBans > 0) return '#fcd34d'; // amber-300
                if (d.isCenter) return '#6ee7b7'; // emerald-300
                return '#6ee7b7'; // emerald-300
            })
            .attr('stroke-width', d => d.isCenter ? 3 : 2)
            .style('cursor', 'pointer')
            .on('mouseover', function(event, d) {
                const banStatus = d.vacBanned ? 'VAC Banned' : d.gameBans > 0 ? `${d.gameBans} Game Ban(s)` : 'No Bans';
                const friendInfo = d.friendBanCount > 0 ? `${d.friendBanCount} friends with bans` : 'No banned friends';
                setTooltip({
                    visible: true,
                    x: event.pageX,
                    y: event.pageY,
                    content: `${d.name}\n${banStatus}\n${friendInfo}`,
                });
                d3Selection.select(this).attr('stroke-width', d.isCenter ? 4 : 3);
            })
            .on('mouseout', function(_, d) {
                setTooltip({visible: false, x: 0, y: 0, content: ''});
                d3Selection.select(this).attr('stroke-width', d.isCenter ? 3 : 2);
            })
            .on('mousemove', (event) => {
                setTooltip(prev => ({...prev, x: event.pageX, y: event.pageY}));
            });

        // Remove text labels - tooltips only now

        // Create force simulation
        const simulation = d3Force.forceSimulation(nodes)
            .force('link', d3Force.forceLink<NetworkNode, NetworkLink>(links)
                .id(d => d.id)
                .distance(d => {
                    const source = d.source as NetworkNode;
                    return source.isCenter ? 100 : 60;
                })
            )
            .force('charge', d3Force.forceManyBody().strength(-100))
            .force('center', d3Force.forceCenter(width / 2, height / 2))
            .force('collision', d3Force.forceCollide<NetworkNode>().radius((d: NetworkNode) => {
                if (d.isCenter) return 16;
                return Math.max(5, Math.min(12, 5 + d.friendBanCount / 5));
            }));

        // Update positions on each tick
        simulation.on('tick', () => {
            link
                .attr('x1', d => (d.source as NetworkNode).x!)
                .attr('y1', d => (d.source as NetworkNode).y!)
                .attr('x2', d => (d.target as NetworkNode).x!)
                .attr('y2', d => (d.target as NetworkNode).y!);

            node
                .attr('cx', d => d.x!)
                .attr('cy', d => d.y!);
        });

        // Add drag behavior (except for center node)
        const drag = d3Drag.drag<SVGCircleElement, NetworkNode>()
            .on('start', (event, d) => {
                if (!event.active) simulation.alphaTarget(0.3).restart();
                if (!d.isCenter) {
                    d.fx = d.x;
                    d.fy = d.y;
                }
            })
            .on('drag', (event, d) => {
                if (!d.isCenter) {
                    d.fx = event.x;
                    d.fy = event.y;
                }
            })
            .on('end', (event, d) => {
                if (!event.active) simulation.alphaTarget(0);
                if (!d.isCenter) {
                    d.fx = null;
                    d.fy = null;
                }
            });

        node.call(drag as any);

        return () => {
            simulation.stop();
        };
    }, [mainProfile, friends, friendsOfFriends, dimensions, setTooltip]);

    return (
        <div className="fixed inset-0 z-50 bg-gray-50 dark:bg-gray-950">
            {/* Header */}
            <div className="absolute top-0 left-0 right-0 z-10 bg-gray-50 dark:bg-gray-950 border-b border-gray-200 dark:border-gray-800 p-4 flex items-center justify-between">
                <div>
                    <h2 className="text-xl font-semibold text-gray-900 dark:text-gray-100">Friends Network</h2>
                    <p className="text-sm text-gray-600 dark:text-gray-400">
                        {mainProfile.persona}'s network (depth 2)
                    </p>
                </div>
                <button
                    onClick={onClose}
                    className="icon-button text-gray-900 dark:text-gray-100"
                    aria-label="Close"
                >
                    <svg className="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M6 18L18 6M6 6l12 12"/>
                    </svg>
                </button>
            </div>

            {/* Legend - styled like profile section card */}
            <div className="absolute bottom-4 left-4 z-10 card p-3 text-sm">
                <div className="font-semibold mb-2">Legend</div>
                <div className="space-y-1.5">
                    <div className="flex items-center gap-2">
                        <div className="w-3 h-3 rounded-full bg-rose-500 ring-2 ring-rose-300" style={{opacity: 0.8}}></div>
                        <span className="text-gray-700 dark:text-gray-300">VAC Banned</span>
                    </div>
                    <div className="flex items-center gap-2">
                        <div className="w-3 h-3 rounded-full bg-amber-500 ring-2 ring-amber-300" style={{opacity: 0.8}}></div>
                        <span className="text-gray-700 dark:text-gray-300">Game Banned</span>
                    </div>
                    <div className="flex items-center gap-2">
                        <div className="w-3 h-3 rounded-full bg-emerald-500 ring-2 ring-emerald-300" style={{opacity: 0.8}}></div>
                        <span className="text-gray-700 dark:text-gray-300">No Bans</span>
                    </div>
                    <div className="text-xs text-gray-500 dark:text-gray-400 mt-2 pt-1.5 border-t border-gray-200 dark:border-gray-700">
                        Node size = friends with bans
                    </div>
                </div>
            </div>

            {/* Tooltip */}
            {tooltip.visible && (
                <div
                    ref={tooltipRef}
                    className="fixed z-50 pointer-events-none card p-2 text-sm whitespace-pre-line"
                    style={{
                        left: tooltip.x + 10,
                        top: tooltip.y + 10,
                    }}
                >
                    {tooltip.content}
                </div>
            )}

            {/* Graph */}
            <svg
                ref={svgRef}
                width={dimensions.width}
                height={dimensions.height}
                className="absolute inset-0"
            />
        </div>
    );
}

export default NetworkGraph;
